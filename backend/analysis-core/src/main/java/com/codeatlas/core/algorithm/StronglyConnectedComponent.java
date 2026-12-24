package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.EdgeKey;

import java.util.List;

/**
 * Strongly connected component computed by {@link TarjanSccFinder}.
 * A component is cyclic if it has more than 1 node OR consists of a single node with a self-loop.
 */
public record StronglyConnectedComponent(
        int id,
        List<String> nodeIds,
        boolean cyclic,
        boolean selfLoop,
        List<EdgeKey> internalEdges,
        List<String> representativeCycle
) {
    public StronglyConnectedComponent {
        nodeIds = List.copyOf(nodeIds);
        internalEdges = List.copyOf(internalEdges);
        representativeCycle = List.copyOf(representativeCycle);
    }

    public int size() {
        return nodeIds.size();
    }
}
