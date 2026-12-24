package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TraversalAndCycleTest {

    @Test
    void bfsComputesShortestPathsAcrossMultipleRoutes() {
        // A -> B -> D (length 2) and A -> D (length 1)
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addNode("c", "src/c.ts")
                .addNode("d", "src/d.ts")
                .addEdge("a", "b")
                .addEdge("b", "c")
                .addEdge("c", "d")
                .addEdge("a", "d")
                .build();

        BfsResult forward = BfsTraversal.traverse(graph, "a", TraversalDirection.FORWARD);
        assertEquals(0, forward.distances().get("a"));
        assertEquals(1, forward.distances().get("d"));
        assertEquals(Optional.of(List.of("a", "d")), forward.shortestPathTo("d"));

        // Depth-limited BFS stops at depth 1
        BfsResult limited = BfsTraversal.traverse(graph, "a", TraversalDirection.FORWARD, 1);
        assertEquals(Set.of("a", "b", "d"), limited.distances().keySet());
        assertEquals(Optional.empty(), limited.shortestPathTo("c"));
    }

    @Test
    void dfsVisitsAllDisconnectedComponents() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addNode("c", "src/c.ts")
                .addNode("d", "src/d.ts")
                .addEdge("a", "b")
                .addEdge("c", "d")
                .build();

        DfsResult result = DfsTraversal.traverseAll(graph, TraversalDirection.FORWARD);
        assertEquals(4, result.visitOrder().size());
        assertEquals(4, result.postOrder().size());
        assertEquals(List.of("a", "b", "c", "d"), result.visitOrder());
        assertEquals(List.of("b", "a", "d", "c"), result.postOrder());
    }

    @Test
    void detectsNoCyclesInEmptySingleNodeAndDiamondDag() {
        assertFalse(CycleDetector.detect(DependencyGraph.empty()).hasCycle());

        DependencyGraph single = DependencyGraph.builder().addNode("a", "src/a.ts").build();
        assertFalse(CycleDetector.detect(single).hasCycle());

        // Diamond DAG: A -> B, A -> C, B -> D, C -> D
        DependencyGraph diamond = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addNode("c", "src/c.ts")
                .addNode("d", "src/d.ts")
                .addEdge("a", "b")
                .addEdge("a", "c")
                .addEdge("b", "d")
                .addEdge("c", "d")
                .build();
        CycleDetectionResult result = CycleDetector.detect(diamond);
        assertFalse(result.hasCycle());
        assertTrue(result.cycles().isEmpty());
    }

    @Test
    void detectsSelfLoopTwoNodeCycleAndLongCycleInDisconnectedGraph() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("self", "src/self.ts")
                .addNode("x", "src/x.ts")
                .addNode("y", "src/y.ts")
                .addNode("p", "src/p.ts")
                .addNode("q", "src/q.ts")
                .addNode("r", "src/r.ts")
                .addNode("clean", "src/clean.ts")
                .addEdge("self", "self")
                .addEdge("x", "y")
                .addEdge("y", "x")
                .addEdge("p", "q")
                .addEdge("q", "r")
                .addEdge("r", "p")
                .build();

        CycleDetectionResult result = CycleDetector.detect(graph);
        assertTrue(result.hasCycle());
        assertEquals(3, result.cycles().size());
        assertTrue(result.cycles().stream().anyMatch(CyclePath::isSelfLoop));
        assertTrue(result.cycles().stream().anyMatch(c -> c.length() == 2));
        assertTrue(result.cycles().stream().anyMatch(c -> c.length() == 3));
    }
}
