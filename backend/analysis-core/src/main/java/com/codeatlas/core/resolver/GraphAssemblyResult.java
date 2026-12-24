package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyGraph;

import java.util.List;

/**
 * Combined output of dependency resolution and graph construction, ready for graph
 * algorithm execution and database persistence.
 */
public record GraphAssemblyResult(
        DependencyGraph graph,
        List<ResolvedDependency> allDependencies,
        List<ParsedFileResult> files,
        List<ParsedIssue> allIssues,
        int resolvedCount,
        int externalCount,
        int unresolvedCount,
        int unsupportedDynamicCount
) {
    public GraphAssemblyResult {
        allDependencies = List.copyOf(allDependencies);
        files = List.copyOf(files);
        allIssues = List.copyOf(allIssues);
    }
}
