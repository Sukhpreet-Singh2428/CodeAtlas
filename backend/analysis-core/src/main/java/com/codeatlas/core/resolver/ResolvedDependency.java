package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;

/**
 * Result of resolving one extracted import specifier against project source files.
 * {@code targetFileId} and {@code targetPath} are {@code null} unless {@code status == RESOLVED}.
 */
public record ResolvedDependency(
        String sourceFileId,
        String sourcePath,
        String targetFileId,
        String targetPath,
        String originalSpecifier,
        DependencyKind kind,
        ResolutionStatus status,
        boolean typeOnly,
        int sourceLine,
        int sourceColumn
) {
    public boolean isResolved() {
        return status == ResolutionStatus.RESOLVED && targetFileId != null;
    }
}
