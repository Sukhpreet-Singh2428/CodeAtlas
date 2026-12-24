package com.codeatlas.core.algorithm;

import java.util.List;

/**
 * Closed directed cycle path starting and ending with the same node id
 * (e.g. {@code [A, B, A]} or {@code [A, A]} for a self-loop).
 */
public record CyclePath(List<String> nodeIds) {
    public CyclePath {
        if (nodeIds == null || nodeIds.size() < 2) {
            throw new IllegalArgumentException("CyclePath must contain at least 2 entries (closed loop)");
        }
        nodeIds = List.copyOf(nodeIds);
    }

    public int length() {
        return nodeIds.size() - 1;
    }

    public boolean isSelfLoop() {
        return nodeIds.size() == 2 && nodeIds.get(0).equals(nodeIds.get(1));
    }
}
