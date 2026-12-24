package com.codeatlas.core.algorithm;

import java.util.List;

/**
 * Result returned by {@link CycleDetector}.
 */
public record CycleDetectionResult(
        boolean hasCycle,
        List<CyclePath> cycles
) {
    public CycleDetectionResult {
        cycles = List.copyOf(cycles);
    }
}
