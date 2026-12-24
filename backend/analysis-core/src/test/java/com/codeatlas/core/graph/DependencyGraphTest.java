package com.codeatlas.core.graph;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyGraphTest {

    @Test
    void buildsEmptyGraph() {
        DependencyGraph graph = DependencyGraph.empty();
        assertTrue(graph.isEmpty());
        assertEquals(0, graph.nodeCount());
        assertEquals(0, graph.edgeCount());
        assertEquals(0, graph.statementCount());
    }

    @Test
    void enforcesDirectedEdgeSemanticsAndDualAdjacency() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addEdge(new DependencyEdge("a", "b", "./b", DependencyKind.ES_NAMED, false, 2, 0))
                .build();

        assertEquals(Set.of("b"), graph.getDependencies("a"));
        assertEquals(Set.of(), graph.getDependents("a"));
        assertEquals(Set.of(), graph.getDependencies("b"));
        assertEquals(Set.of("a"), graph.getDependents("b"));
        assertEquals(1, graph.getOutDegree("a"));
        assertEquals(0, graph.getInDegree("a"));
        assertEquals(0, graph.getOutDegree("b"));
        assertEquals(1, graph.getInDegree("b"));
        assertTrue(graph.hasEdge("a", "b"));
        assertFalse(graph.hasEdge("b", "a"));
    }

    @Test
    void preservesParallelImportStatementMetadataSeparatelyFromUniqueEdges() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addEdge(new DependencyEdge("a", "b", "./b", DependencyKind.ES_NAMED, false, 1, 0))
                .addEdge(new DependencyEdge("a", "b", "./b", DependencyKind.ES_TYPE_ONLY, true, 2, 0))
                .build();

        assertEquals(1, graph.edgeCount());
        assertEquals(2, graph.statementCount());
        List<DependencyEdge> statements = graph.getEdgeStatements("a", "b");
        assertEquals(2, statements.size());
        assertEquals(DependencyKind.ES_NAMED, statements.get(0).kind());
        assertEquals(DependencyKind.ES_TYPE_ONLY, statements.get(1).kind());
        assertTrue(statements.get(1).typeOnly());
    }

    @Test
    void normalizesWindowsAndDotRelativePaths() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", ".\\src\\services\\userService.ts")
                .build();

        FileNode node = graph.findByPath("./src/services/userService.ts").orElseThrow();
        assertEquals("src/services/userService.ts", node.relativePath());
        assertEquals("src/services", node.folder());
        assertEquals("userService.ts", node.fileName());
        assertEquals("TypeScript", node.language());
        assertEquals(".ts", node.extension());
    }

    @Test
    void rejectsUnknownEndpointsAndDuplicatePaths() {
        DependencyGraph.Builder builder = DependencyGraph.builder()
                .addNode("a", "src/a.ts");

        assertThrows(IllegalArgumentException.class, () -> builder.addNode("b", "src/a.ts"));
        assertThrows(IllegalArgumentException.class, () -> builder.addEdge("a", "missing"));
        assertThrows(IllegalArgumentException.class, () -> builder.addEdge("missing", "a"));
    }

    @Test
    void exposesUnmodifiableAdjacencyViews() {
        DependencyGraph graph = DependencyGraph.builder()
                .addNode("a", "src/a.ts")
                .addNode("b", "src/b.ts")
                .addEdge("a", "b")
                .build();

        assertThrows(UnsupportedOperationException.class, () -> graph.getDependencies("a").add("c"));
        assertThrows(UnsupportedOperationException.class, () -> graph.getDependents("b").add("c"));
    }
}
