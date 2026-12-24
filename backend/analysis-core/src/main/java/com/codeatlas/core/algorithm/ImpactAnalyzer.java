package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyEdge;
import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.FileNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Computes change-impact blast radius by running BFS over the <b>reverse dependency graph</b>.
 *
 * <p>If file {@code A -> B} means {@code A} imports {@code B}, then modifying {@code B}
 * potentially affects every file reachable from {@code B} along incoming edges
 * ({@code reverseAdj}):</p>
 * <ul>
 *   <li>Distance 1 = direct dependents (files directly importing {@code target}).</li>
 *   <li>Distance &ge; 2 = transitive dependents (indirectly importing through chains).</li>
 * </ul>
 *
 * <p>Complexity: O(V + E) time worst-case, O(V) space.</p>
 */
public final class ImpactAnalyzer {

    private ImpactAnalyzer() {
    }

    public static ImpactAnalysisResult analyze(DependencyGraph graph, String targetNodeId) {
        return analyze(graph, targetNodeId, null);
    }

    public static ImpactAnalysisResult analyze(
            DependencyGraph graph,
            String targetNodeId,
            Integer maxDepth
    ) {
        Objects.requireNonNull(graph, "graph must not be null");
        FileNode target = graph.requireNode(targetNodeId);

        BfsResult bfs = BfsTraversal.traverse(graph, targetNodeId, TraversalDirection.REVERSE, maxDepth);

        List<ImpactedFile> direct = new ArrayList<>();
        List<ImpactedFile> transitive = new ArrayList<>();
        Set<String> affectedFolders = new TreeSet<>();
        int maxDistance = 0;

        for (Map.Entry<String, Integer> entry : bfs.distances().entrySet()) {
            String nodeId = entry.getKey();
            int distance = entry.getValue();
            if (distance == 0) {
                continue; // Exclude target itself, even if it sits in a cycle.
            }

            FileNode file = graph.requireNode(nodeId);
            if (!file.folder().isEmpty()) {
                affectedFolders.add(file.folder());
            }
            if (distance > maxDistance) {
                maxDistance = distance;
            }

            // Reconstruct path from dependent -> ... -> target (import direction).
            List<String> importPath = bfs.shortestPathTo(nodeId)
                    .map(ImpactAnalyzer::reversed)
                    .orElse(List.of());

            List<String> specifiers = List.of();
            List<DependencyKind> kinds = List.of();
            if (distance == 1) {
                List<DependencyEdge> edges = graph.getEdgeStatements(nodeId, targetNodeId);
                Set<String> uniqueSpecs = new LinkedHashSet<>();
                Set<DependencyKind> uniqueKinds = new LinkedHashSet<>();
                for (DependencyEdge edge : edges) {
                    if (!edge.originalSpecifier().isEmpty()) {
                        uniqueSpecs.add(edge.originalSpecifier());
                    }
                    uniqueKinds.add(edge.kind());
                }
                specifiers = List.copyOf(uniqueSpecs);
                kinds = List.copyOf(uniqueKinds);
            }

            ImpactedFile impacted = new ImpactedFile(
                    nodeId,
                    file.relativePath(),
                    file.folder(),
                    distance,
                    importPath,
                    specifiers,
                    kinds
            );

            if (distance == 1) {
                direct.add(impacted);
            } else {
                transitive.add(impacted);
            }
        }

        direct.sort(Comparator.comparing(ImpactedFile::relativePath));
        transitive.sort(Comparator
                .comparingInt(ImpactedFile::distance)
                .thenComparing(ImpactedFile::relativePath));

        int totalAffected = direct.size() + transitive.size();
        int totalFiles = graph.nodeCount();
        double percentage = totalFiles == 0
                ? 0.0
                : Math.round((totalAffected * 10000.0) / totalFiles) / 100.0;

        return new ImpactAnalysisResult(
                target,
                totalFiles,
                direct.size(),
                transitive.size(),
                totalAffected,
                percentage,
                maxDistance,
                List.copyOf(affectedFolders),
                direct,
                transitive
        );
    }

    private static List<String> reversed(List<String> list) {
        List<String> copy = new ArrayList<>(list);
        Collections.reverse(copy);
        return List.copyOf(copy);
    }
}
