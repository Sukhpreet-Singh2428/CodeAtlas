package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.EdgeKey;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Iterative single-pass Tarjan's Strongly Connected Components (SCC) algorithm.
 *
 * <p>Uses explicit DFS call frames so very deep chains (e.g., 5,000+ nodes) never
 * trigger {@link StackOverflowError}.</p>
 *
 * <p>A single vertex with a self-loop ({@code v -> v}) is explicitly marked as a
 * cyclic SCC of size 1.</p>
 *
 * <p>Complexity: O(V + E) time, O(V) space.</p>
 */
public final class TarjanSccFinder {

    private TarjanSccFinder() {
    }

    public static SccResult findStronglyConnectedComponents(DependencyGraph graph) {
        Objects.requireNonNull(graph, "graph must not be null");

        Map<String, Integer> discoveryIndex = new HashMap<>();
        Map<String, Integer> lowLink = new HashMap<>();
        Deque<String> tarjanStack = new ArrayDeque<>();
        Set<String> onStack = new HashSet<>();
        List<List<String>> rawComponents = new ArrayList<>();
        int nextIndex = 0;

        for (String root : graph.nodeIds()) {
            if (discoveryIndex.containsKey(root)) {
                continue;
            }

            Deque<Frame> callStack = new ArrayDeque<>();
            discoveryIndex.put(root, nextIndex);
            lowLink.put(root, nextIndex);
            nextIndex++;
            tarjanStack.push(root);
            onStack.add(root);
            callStack.push(new Frame(root, graph.getDependencies(root).iterator()));

            while (!callStack.isEmpty()) {
                Frame current = callStack.peek();
                if (current.neighbors.hasNext()) {
                    String neighbor = current.neighbors.next();
                    if (!discoveryIndex.containsKey(neighbor)) {
                        discoveryIndex.put(neighbor, nextIndex);
                        lowLink.put(neighbor, nextIndex);
                        nextIndex++;
                        tarjanStack.push(neighbor);
                        onStack.add(neighbor);
                        callStack.push(new Frame(neighbor, graph.getDependencies(neighbor).iterator()));
                    } else if (onStack.contains(neighbor)) {
                        int updated = Math.min(lowLink.get(current.nodeId), discoveryIndex.get(neighbor));
                        lowLink.put(current.nodeId, updated);
                    }
                } else {
                    callStack.pop();
                    String v = current.nodeId;
                    if (lowLink.get(v).equals(discoveryIndex.get(v))) {
                        List<String> component = new ArrayList<>();
                        while (true) {
                            String member = tarjanStack.pop();
                            onStack.remove(member);
                            component.add(member);
                            if (member.equals(v)) {
                                break;
                            }
                        }
                        Collections.sort(component);
                        rawComponents.add(component);
                    }
                    if (!callStack.isEmpty()) {
                        String parent = callStack.peek().nodeId;
                        int updated = Math.min(lowLink.get(parent), lowLink.get(v));
                        lowLink.put(parent, updated);
                    }
                }
            }
        }

        // Deterministic ordering: cyclic components first (largest first), then acyclic by nodeId.
        List<RawMeta> sorted = new ArrayList<>(rawComponents.size());
        for (List<String> members : rawComponents) {
            boolean selfLoop = members.size() == 1 && graph.hasSelfLoop(members.get(0));
            boolean cyclic = members.size() > 1 || selfLoop;
            sorted.add(new RawMeta(members, cyclic, selfLoop));
        }
        sorted.sort(Comparator
                .comparing(RawMeta::cyclic).reversed()
                .thenComparing(Comparator.comparingInt((RawMeta m) -> m.members.size()).reversed())
                .thenComparing(m -> m.members.get(0)));

        List<StronglyConnectedComponent> components = new ArrayList<>(sorted.size());
        Map<String, Integer> nodeToSccId = new LinkedHashMap<>();
        Set<EdgeKey> cycleEdges = new LinkedHashSet<>();

        int sccId = 1;
        for (RawMeta meta : sorted) {
            Set<String> memberSet = new HashSet<>(meta.members);
            List<EdgeKey> internalEdges = new ArrayList<>();
            for (String u : meta.members) {
                nodeToSccId.put(u, sccId);
                for (String v : graph.getDependencies(u)) {
                    if (memberSet.contains(v)) {
                        EdgeKey edge = new EdgeKey(u, v);
                        internalEdges.add(edge);
                        if (meta.cyclic) {
                            cycleEdges.add(edge);
                        }
                    }
                }
            }
            List<String> repCycle = meta.cyclic
                    ? extractRepresentativeCycle(graph, meta.members, memberSet, meta.selfLoop)
                    : List.of();
            components.add(new StronglyConnectedComponent(
                    sccId, meta.members, meta.cyclic, meta.selfLoop, internalEdges, repCycle));
            sccId++;
        }

        return new SccResult(components, nodeToSccId, cycleEdges);
    }

    /**
     * Finds a short closed cycle inside a cyclic SCC using BFS starting from its first member.
     */
    private static List<String> extractRepresentativeCycle(
            DependencyGraph graph,
            List<String> members,
            Set<String> memberSet,
            boolean selfLoop
    ) {
        String start = members.get(0);
        if (selfLoop) {
            return List.of(start, start);
        }

        Map<String, String> parent = new HashMap<>();
        Deque<String> queue = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();

        for (String next : graph.getDependencies(start)) {
            if (!memberSet.contains(next)) {
                continue;
            }
            if (next.equals(start)) {
                return List.of(start, start);
            }
            if (visited.add(next)) {
                parent.put(next, start);
                queue.addLast(next);
            }
        }

        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            for (String next : graph.getDependencies(current)) {
                if (!memberSet.contains(next)) {
                    continue;
                }
                if (next.equals(start)) {
                    List<String> cycle = new ArrayList<>();
                    cycle.add(start);
                    String cursor = current;
                    while (cursor != null && !cursor.equals(start)) {
                        cycle.add(cursor);
                        cursor = parent.get(cursor);
                    }
                    cycle.add(start);
                    Collections.reverse(cycle);
                    return cycle;
                }
                if (visited.add(next)) {
                    parent.put(next, current);
                    queue.addLast(next);
                }
            }
        }

        return List.of();
    }

    private record Frame(String nodeId, Iterator<String> neighbors) {
    }

    private record RawMeta(List<String> members, boolean cyclic, boolean selfLoop) {
    }
}
