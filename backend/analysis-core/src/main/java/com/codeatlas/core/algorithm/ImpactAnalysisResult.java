package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.FileNode;

import java.util.List;

/**
 * Graph-derived change-impact result for modifying {@code targetNode}.
 * All metrics come strictly from reverse-graph BFS properties (no arbitrary scores).
 */
public record ImpactAnalysisResult(
        FileNode targetNode,
        int totalGraphFiles,
        int directDependentCount,
        int transitiveDependentCount,
        int totalAffectedCount,
        double affectedPercentage,
        int maxTraversalDepth,
        List<String> affectedFolders,
        List<ImpactedFile> directDependents,
        List<ImpactedFile> transitiveDependents
) {
    public ImpactAnalysisResult {
        affectedFolders = List.copyOf(affectedFolders);
        directDependents = List.copyOf(directDependents);
        transitiveDependents = List.copyOf(transitiveDependents);
    }
}
