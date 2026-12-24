package com.codeatlas.core.algorithm;

import com.codeatlas.core.graph.DependencyGraph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Iterative 3-color DFS directed cycle detector.
 *
 * <p>Node states:</p>
 * <ul>
 *   <li><b>WHITE</b> (absent from color map): unvisited.</li>
 *   <li><b>GRAY</b>: currently on the active DFS stack.</li>
 *   <li><b>BLACK</b>: fully explored. Edges into BLACK nodes are cross/forward edges
 *       (e.g., diamond DAGs), never cycles.</li>
 * </ul>
 *
 * <p>An edge {@code u -> v} forms a directed cycle if and only if {@code v} is GRAY
 * (a back edge, including self-loops where {@code u == v}).</p>
 *
 * <p>Complexity: O(V + E) time, O(V) space (iterative stack — no recursion overflow).</p>
 */
public final class CycleDetector {

    private static final int GRAY = 1;
    private static final int BLACK = 2;

    private CycleDetector() {
    }

    public static CycleDetectionResult detect(DependencyGraph graph) {
        Objects.requireNonNull(graph, "graph must not be null");

        Map<String, Integer> color = new HashMap<>();
        List<CyclePath> cycles = new ArrayList<>();
        Set<String> seenCycleSignatures = new HashSet<>();

        for (String start : graph.nodeIds()) {
            if (color.containsKey(start)) {
                continue;
            }

            Deque<Frame> callStack = new ArrayDeque<>();
            List<String> activePath = new ArrayList<>();
            Map<String, Integer> activeIndex = new HashMap<>();

            color.put(start, GRAY);
            activeIndex.put(start, 0);
            activePath.add(start);
            callStack.push(new Frame(start, graph.getDependencies(start).iterator()));

            while (!callStack.isEmpty()) {
                Frame current = callStack.peek();
                if (current.neighbors.hasNext()) {
                    String next = current.neighbors.next();
                    Integer nextColor = color.get(next);
                    if (nextColor == null) {
                        color.put(next, GRAY);
                        activeIndex.put(next, activePath.size());
                        activePath.add(next);
                        callStack.push(new Frame(next, graph.getDependencies(next).iterator()));
                    } else if (nextColor == GRAY) {
                        int loopStart = activeIndex.get(next);
                        List<String> cycleNodes = new ArrayList<>(activePath.subList(loopStart, activePath.size()));
                        String signature = canonicalCycleSignature(cycleNodes);
                        if (seenCycleSignatures.add(signature)) {
                            cycleNodes.add(next); // close the loop: [..., next]
                            cycles.add(new CyclePath(cycleNodes));
                        }
                    }
                } else {
                    callStack.pop();
                    activePath.remove(activePath.size() - 1);
                    activeIndex.remove(current.nodeId);
                    color.put(current.nodeId, BLACK);
                }
            }
        }

        return new CycleDetectionResult(!cycles.isEmpty(), cycles);
    }

    private static String canonicalCycleSignature(List<String> cycleNodes) {
        if (cycleNodes.size() == 1) {
            return cycleNodes.get(0);
        }
        int minPos = 0;
        for (int i = 1; i < cycleNodes.size(); i++) {
            if (cycleNodes.get(i).compareTo(cycleNodes.get(minPos)) < 0) {
                minPos = i;
            }
        }
        List<String> rotated = new ArrayList<>(cycleNodes.size());
        for (int i = 0; i < cycleNodes.size(); i++) {
            rotated.add(cycleNodes.get((minPos + i) % cycleNodes.size()));
        }
        return String.join("\0", rotated);
    }

    private record Frame(String nodeId, Iterator<String> neighbors) {
    }
}
