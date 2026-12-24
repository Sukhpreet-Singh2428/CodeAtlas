package com.codeatlas.core.graph;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable directed dependency graph backed by dual adjacency lists.
 *
 * <p><b>Direction invariant:</b> A directed edge {@code A -> B} always means
 * file {@code A} imports or depends on file {@code B}.</p>
 * <ul>
 *   <li>{@code forwardAdj.get(A)} holds outgoing dependencies (files {@code A} imports).</li>
 *   <li>{@code reverseAdj.get(B)} holds incoming dependents (files that import {@code B}).</li>
 *   <li>{@code edgeMetadata} preserves every individual import statement when multiple
 *       statements connect the same pair {@code (A, B)}.</li>
 * </ul>
 *
 * <p>Space complexity: O(V + E + S), where V = nodes, E = unique directed edges,
 * S = raw import statement metadata entries.</p>
 */
public final class DependencyGraph {

    private final Map<String, FileNode> nodes;
    private final Map<String, String> pathToNodeId;
    private final Map<String, Set<String>> forwardAdj;
    private final Map<String, Set<String>> reverseAdj;
    private final Map<EdgeKey, List<DependencyEdge>> edgeMetadata;
    private final int edgeCount;
    private final int statementCount;

    private DependencyGraph(Builder builder) {
        this.nodes = Collections.unmodifiableMap(new LinkedHashMap<>(builder.nodes));
        this.pathToNodeId = Collections.unmodifiableMap(new LinkedHashMap<>(builder.pathToNodeId));

        Map<String, Set<String>> fwd = new LinkedHashMap<>();
        Map<String, Set<String>> rev = new LinkedHashMap<>();
        int uniqueEdges = 0;
        for (String id : builder.nodes.keySet()) {
            Set<String> outgoing = Collections.unmodifiableSet(new LinkedHashSet<>(builder.forwardAdj.get(id)));
            Set<String> incoming = Collections.unmodifiableSet(new LinkedHashSet<>(builder.reverseAdj.get(id)));
            fwd.put(id, outgoing);
            rev.put(id, incoming);
            uniqueEdges += outgoing.size();
        }
        this.forwardAdj = Collections.unmodifiableMap(fwd);
        this.reverseAdj = Collections.unmodifiableMap(rev);

        Map<EdgeKey, List<DependencyEdge>> meta = new LinkedHashMap<>();
        int rawCount = 0;
        for (Map.Entry<EdgeKey, List<DependencyEdge>> entry : builder.edgeMetadata.entrySet()) {
            List<DependencyEdge> list = List.copyOf(entry.getValue());
            meta.put(entry.getKey(), list);
            rawCount += list.size();
        }
        this.edgeMetadata = Collections.unmodifiableMap(meta);
        this.edgeCount = uniqueEdges;
        this.statementCount = rawCount;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static DependencyGraph empty() {
        return builder().build();
    }

    public int nodeCount() {
        return nodes.size();
    }

    public int edgeCount() {
        return edgeCount;
    }

    public int statementCount() {
        return statementCount;
    }

    public boolean isEmpty() {
        return nodes.isEmpty();
    }

    public boolean containsNode(String nodeId) {
        return nodes.containsKey(nodeId);
    }

    public FileNode requireNode(String nodeId) {
        FileNode node = nodes.get(nodeId);
        if (node == null) {
            throw new IllegalArgumentException("Unknown graph node id: " + nodeId);
        }
        return node;
    }

    public Optional<FileNode> getNode(String nodeId) {
        return Optional.ofNullable(nodes.get(nodeId));
    }

    public Optional<FileNode> findByPath(String relativePath) {
        if (relativePath == null) {
            return Optional.empty();
        }
        String normalized = relativePath.replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        String id = pathToNodeId.get(normalized);
        return id == null ? Optional.empty() : Optional.ofNullable(nodes.get(id));
    }

    public Set<String> nodeIds() {
        return nodes.keySet();
    }

    public Collection<FileNode> nodes() {
        return nodes.values();
    }

    /**
     * Outgoing dependencies: files that {@code nodeId} imports ({@code nodeId -> dep}).
     */
    public Set<String> getDependencies(String nodeId) {
        requireNode(nodeId);
        return forwardAdj.get(nodeId);
    }

    /**
     * Incoming dependents: files that import {@code nodeId} ({@code dependent -> nodeId}).
     */
    public Set<String> getDependents(String nodeId) {
        requireNode(nodeId);
        return reverseAdj.get(nodeId);
    }

    public int getOutDegree(String nodeId) {
        return getDependencies(nodeId).size();
    }

    public int getInDegree(String nodeId) {
        return getDependents(nodeId).size();
    }

    public boolean hasEdge(String sourceId, String targetId) {
        if (!nodes.containsKey(sourceId) || !nodes.containsKey(targetId)) {
            return false;
        }
        return forwardAdj.get(sourceId).contains(targetId);
    }

    public boolean hasSelfLoop(String nodeId) {
        return hasEdge(nodeId, nodeId);
    }

    public Set<EdgeKey> uniqueEdges() {
        return edgeMetadata.keySet();
    }

    public List<DependencyEdge> getEdgeStatements(String sourceId, String targetId) {
        return edgeMetadata.getOrDefault(new EdgeKey(sourceId, targetId), List.of());
    }

    public List<DependencyEdge> getEdgeStatements(EdgeKey key) {
        return edgeMetadata.getOrDefault(key, List.of());
    }

    public static final class Builder {
        private final Map<String, FileNode> nodes = new LinkedHashMap<>();
        private final Map<String, String> pathToNodeId = new LinkedHashMap<>();
        private final Map<String, Set<String>> forwardAdj = new LinkedHashMap<>();
        private final Map<String, Set<String>> reverseAdj = new LinkedHashMap<>();
        private final Map<EdgeKey, List<DependencyEdge>> edgeMetadata = new LinkedHashMap<>();

        private Builder() {
        }

        public Builder addNode(FileNode node) {
            if (node == null) {
                throw new IllegalArgumentException("node must not be null");
            }
            String existingIdForPath = pathToNodeId.get(node.relativePath());
            if (existingIdForPath != null && !existingIdForPath.equals(node.id())) {
                throw new IllegalArgumentException(
                        "Duplicate relativePath '" + node.relativePath() + "' already bound to node " + existingIdForPath);
            }
            nodes.put(node.id(), node);
            pathToNodeId.put(node.relativePath(), node.id());
            forwardAdj.computeIfAbsent(node.id(), k -> new LinkedHashSet<>());
            reverseAdj.computeIfAbsent(node.id(), k -> new LinkedHashSet<>());
            return this;
        }

        public Builder addNode(String id, String relativePath) {
            return addNode(FileNode.of(id, relativePath));
        }

        public Builder addEdge(DependencyEdge edge) {
            if (edge == null) {
                throw new IllegalArgumentException("edge must not be null");
            }
            if (!nodes.containsKey(edge.sourceId())) {
                throw new IllegalArgumentException("Source node does not exist: " + edge.sourceId());
            }
            if (!nodes.containsKey(edge.targetId())) {
                throw new IllegalArgumentException("Target node does not exist: " + edge.targetId());
            }
            forwardAdj.get(edge.sourceId()).add(edge.targetId());
            reverseAdj.get(edge.targetId()).add(edge.sourceId());
            edgeMetadata.computeIfAbsent(edge.key(), k -> new ArrayList<>()).add(edge);
            return this;
        }

        public Builder addEdge(String sourceId, String targetId) {
            return addEdge(new DependencyEdge(sourceId, targetId, targetId, DependencyKind.ES_NAMED, false, 0, 0));
        }

        public DependencyGraph build() {
            return new DependencyGraph(this);
        }
    }
}
