package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.EdgeKey;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Full SCC decomposition produced by {@link TarjanSccFinder}.
 */
public record SccResult(
        List<StronglyConnectedComponent> components,
        Map<String, Integer> nodeToSccId,
        Set<EdgeKey> cycleEdges
) {
    public SccResult {
        components = List.copyOf(components);
        nodeToSccId = Map.copyOf(nodeToSccId);
        cycleEdges = Set.copyOf(cycleEdges);
    }

    public List<StronglyConnectedComponent> cyclicComponents() {
        return components.stream().filter(StronglyConnectedComponent::cyclic).toList();
    }

    public List<StronglyConnectedComponent> acyclicComponents() {
        return components.stream().filter(c -> !c.cyclic()).toList();
    }

    public int filesInCyclesCount() {
        return cyclicComponents().stream().mapToInt(StronglyConnectedComponent::size).sum();
    }

    public boolean hasCycles() {
        return components.stream().anyMatch(StronglyConnectedComponent::cyclic);
    }

    public boolean isNodeInCycle(String nodeId) {
        Integer sccId = nodeToSccId.get(nodeId);
        if (sccId == null) {
            return false;
        }
        return components.stream()
                .filter(c -> c.id() == sccId)
                .findFirst()
                .map(StronglyConnectedComponent::cyclic)
                .orElse(false);
    }

    public boolean isCycleEdge(EdgeKey edge) {
        return cycleEdges.contains(edge);
    }
}
