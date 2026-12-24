package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyKind;

import java.util.List;

/**
 * Represents a file directly or transitively affected by changing a target file.
 * {@code shortestPath} is oriented in import direction: {@code dependent -> ... -> target}.
 */
public record ImpactedFile(
        String nodeId,
        String relativePath,
        String folder,
        int distance,
        List<String> shortestPath,
        List<String> importSpecifiers,
        List<DependencyKind> dependencyKinds
) {
    public ImpactedFile {
        shortestPath = List.copyOf(shortestPath);
        importSpecifiers = List.copyOf(importSpecifiers);
        dependencyKinds = List.copyOf(dependencyKinds);
    }
}
