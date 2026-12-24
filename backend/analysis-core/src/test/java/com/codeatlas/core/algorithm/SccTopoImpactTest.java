package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyEdge;
import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.EdgeKey;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SccTopoImpactTest {

    @Test
    void tarjanTreatsSelfLoopAsCyclicSccOfSizeOne() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addEdge("a", "a")
                .build();

        SccResult result = TarjanSccFinder.findStronglyConnectedComponents(graph);
        assertTrue(result.hasCycles());
        assertEquals(1, result.cyclicComponents().size());
        assertEquals(1, result.acyclicComponents().size());
        StronglyConnectedComponent selfScc = result.cyclicComponents().get(0);
        assertTrue(selfScc.cyclic());
        assertTrue(selfScc.selfLoop());
        assertEquals(List.of("a"), selfScc.nodeIds());
        assertEquals(List.of("a", "a"), selfScc.representativeCycle());
        assertTrue(result.isCycleEdge(new EdgeKey("a", "a")));
        assertTrue(result.isNodeInCycle("a"));
        assertFalse(result.isNodeInCycle("b"));
    }

    @Test
    void tarjanSeparatesMultipleCyclicSccsConnectedByBridgeEdge() {
        // SCC1: a <-> b, SCC2: c -> d -> e -> c, bridge edge b -> c (NOT a cycle edge)
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addNode("c", "src/c.ts")
                .addNode("d", "src/d.ts")
                .addNode("e", "src/e.ts")
                .addNode("leaf", "src/leaf.ts")
                .addEdge("a", "b")
                .addEdge("b", "a")
                .addEdge("b", "c")
                .addEdge("c", "d")
                .addEdge("d", "e")
                .addEdge("e", "c")
                .addEdge("e", "leaf")
                .build();

        SccResult result = TarjanSccFinder.findStronglyConnectedComponents(graph);
        assertEquals(3, result.components().size());
        assertEquals(2, result.cyclicComponents().size());
        assertEquals(5, result.filesInCyclesCount());

        // Cyclic components sorted largest first: SCC #1 has 3 nodes, SCC #2 has 2 nodes.
        assertEquals(List.of("c", "d", "e"), result.cyclicComponents().get(0).nodeIds());
        assertEquals(List.of("a", "b"), result.cyclicComponents().get(1).nodeIds());

        // Bridge edges must NOT be flagged as cycle edges.
        assertFalse(result.isCycleEdge(new EdgeKey("b", "c")));
        assertFalse(result.isCycleEdge(new EdgeKey("e", "leaf")));
        assertTrue(result.isCycleEdge(new EdgeKey("a", "b")));
        assertTrue(result.isCycleEdge(new EdgeKey("c", "d")));
        assertFalse(result.isNodeInCycle("leaf"));

        // Verify representative cycle is closed and valid.
        List<String> rep = result.cyclicComponents().get(0).representativeCycle();
        assertEquals(rep.get(0), rep.get(rep.size() - 1));
        assertTrue(rep.size() >= 4);
    }

    @Test
    void topologicalSortOrdersDependenciesBeforeDependentsOnDag() {
        // app -> routes -> service -> validator
        // routes -> types
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("app", "src/app.ts")
                .addNode("routes", "src/routes.ts")
                .addNode("service", "src/service.ts")
                .addNode("validator", "src/validator.ts")
                .addNode("types", "src/types.ts")
                .addEdge("app", "routes")
                .addEdge("routes", "service")
                .addEdge("service", "validator")
                .addEdge("routes", "types")
                .build();

        TopologicalOrderResult topo = TopologicalSorter.sort(graph);
        assertTrue(topo.available());
        assertTrue(topo.acyclic());
        assertEquals(TopologicalOrderResult.DEPENDENCY_FIRST, topo.orderDirection());
        assertEquals(5, topo.orderedNodeIds().size());

        Map<String, Integer> position = new HashMap<>();
        for (int i = 0; i < topo.orderedNodeIds().size(); i++) {
            position.put(topo.orderedNodeIds().get(i), i);
        }
        // For every dependency u -> v, v must appear before u.
        for (EdgeKey edge : graph.uniqueEdges()) {
            assertTrue(
                    position.get(edge.targetId()) < position.get(edge.sourceId()),
                    () -> "Expected dependency " + edge.targetId() + " before " + edge.sourceId()
            );
        }
    }

    @Test
    void topologicalSortHandlesEmptyAndRejectsCyclicGraphs() {
        TopologicalOrderResult empty = TopologicalSorter.sort(DependencyGraph.empty());
        assertTrue(empty.available());
        assertTrue(empty.orderedNodeIds().isEmpty());

        DependencyGraph cyclic = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addNode("leaf", "src/leaf.ts")
                .addEdge("a", "b")
                .addEdge("b", "a")
                .addEdge("b", "leaf")
                .build();

        TopologicalOrderResult result = TopologicalSorter.sort(cyclic);
        assertFalse(result.available());
        assertFalse(result.acyclic());
        assertTrue(result.orderedNodeIds().isEmpty());
        assertEquals(List.of("a", "b"), result.blockedNodeIds());
        assertTrue(result.reason().contains("1 cyclic"));
    }

    @Test
    void impactAnalysisTraversesReverseEdgesAndSeparatesDirectFromTransitive() {
        // app -> routes -> controller -> userService -> validator
        // userService <-> orderService (cycle!)
        // auth -> validator
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("app", "src/app.ts")
                .addNode("routes", "src/routes/userRoutes.ts")
                .addNode("controller", "src/controllers/userController.ts")
                .addNode("userService", "src/services/userService.ts")
                .addNode("orderService", "src/services/orderService.ts")
                .addNode("auth", "src/middleware/auth.ts")
                .addNode("validator", "src/utils/validator.ts")
                .addEdge("app", "routes")
                .addEdge("routes", "controller")
                .addEdge("controller", "userService")
                .addEdge("userService", "orderService")
                .addEdge("orderService", "userService")
                .addEdge(new DependencyEdge("userService", "validator", "../utils/validator", DependencyKind.ES_NAMED, false, 2, 0))
                .addEdge(new DependencyEdge("auth", "validator", "../utils/validator", DependencyKind.ES_DEFAULT, false, 1, 0))
                .build();

        ImpactAnalysisResult impact = ImpactAnalyzer.analyze(graph, "validator");
        assertEquals(7, impact.totalGraphFiles());
        assertEquals(2, impact.directDependentCount());
        assertEquals(4, impact.transitiveDependentCount());
        assertEquals(6, impact.totalAffectedCount());
        assertEquals(4, impact.maxTraversalDepth());
        assertEquals(85.71, impact.affectedPercentage());

        // Direct dependents preserve import specifiers and kinds.
        ImpactedFile userServiceImpact = impact.directDependents().stream()
                .filter(f -> f.nodeId().equals("userService"))
                .findFirst()
                .orElseThrow();
        assertEquals(List.of("../utils/validator"), userServiceImpact.importSpecifiers());
        assertEquals(List.of(DependencyKind.ES_NAMED), userServiceImpact.dependencyKinds());
        assertEquals(List.of("userService", "validator"), userServiceImpact.shortestPath());

        // Deepest transitive path is oriented dependent -> ... -> target.
        ImpactedFile appImpact = impact.transitiveDependents().stream()
                .filter(f -> f.nodeId().equals("app"))
                .findFirst()
                .orElseThrow();
        assertEquals(4, appImpact.distance());
        assertEquals(List.of("app", "routes", "controller", "userService", "validator"), appImpact.shortestPath());

        // Changing a file inside a cycle terminates cleanly and never includes itself.
        ImpactAnalysisResult cycleImpact = ImpactAnalyzer.analyze(graph, "userService");
        assertTrue(cycleImpact.directDependents().stream().noneMatch(f -> f.nodeId().equals("userService")));
        assertTrue(cycleImpact.transitiveDependents().stream().noneMatch(f -> f.nodeId().equals("userService")));
        assertTrue(cycleImpact.directDependents().stream().anyMatch(f -> f.nodeId().equals("orderService")));

        // Changing an entry point that nothing imports has zero impact.
        ImpactAnalysisResult entryImpact = ImpactAnalyzer.analyze(graph, "app");
        assertEquals(0, entryImpact.totalAffectedCount());
        assertEquals(0.0, entryImpact.affectedPercentage());

        assertThrows(IllegalArgumentException.class, () -> ImpactAnalyzer.analyze(graph, "missing"));
    }

    @Test
    void handlesLargeFiveThousandNodeLinearChainWithoutStackOverflow() {
        int n = 5_000;
        DependencyGraph.Builder builder = DependencyGraph.builder();
        for (int i = 0; i < n; i++) {
            builder.addNode("n" + i, "src/mod" + (i / 100) + "/file" + i + ".ts");
        }
        // n0 -> n1 -> n2 -> ... -> n4999
        for (int i = 0; i < n - 1; i++) {
            builder.addEdge("n" + i, "n" + (i + 1));
        }
        DependencyGraph graph = builder.build();

        assertEquals(n, DfsTraversal.traverseAll(graph, TraversalDirection.FORWARD).visitOrder().size());
        assertFalse(CycleDetector.detect(graph).hasCycle());
        assertFalse(TarjanSccFinder.findStronglyConnectedComponents(graph).hasCycles());

        TopologicalOrderResult topo = TopologicalSorter.sort(graph);
        assertTrue(topo.available());
        assertEquals("n" + (n - 1), topo.orderedNodeIds().get(0));
        assertEquals("n0", topo.orderedNodeIds().get(n - 1));

        ImpactAnalysisResult impact = ImpactAnalyzer.analyze(graph, "n" + (n - 1));
        assertEquals(1, impact.directDependentCount());
        assertEquals(n - 2, impact.transitiveDependentCount());
        assertEquals(n - 1, impact.maxTraversalDepth());
    }

    @Test
    void handlesLargeSyntheticGraphWithEmbeddedCycle() {
        int n = 5_000;
        DependencyGraph.Builder builder = DependencyGraph.builder();
        for (int i = 0; i < n; i++) {
            builder.addNode("n" + i, "src/pkg" + (i % 50) + "/f" + i + ".ts");
        }
        for (int i = 0; i < n - 1; i++) {
            builder.addEdge("n" + i, "n" + (i + 1));
            if (i % 7 == 0 && i + 3 < n) {
                builder.addEdge("n" + i, "n" + (i + 3));
            }
        }
        // Inject one 10-node cycle near the middle.
        builder.addEdge("n2509", "n2500");
        DependencyGraph graph = builder.build();

        SccResult scc = TarjanSccFinder.findStronglyConnectedComponents(graph);
        assertEquals(1, scc.cyclicComponents().size());
        assertEquals(10, scc.cyclicComponents().get(0).size());
        assertTrue(CycleDetector.detect(graph).hasCycle());
        assertFalse(TopologicalSorter.sort(graph).available());
    }
}
