package com.codeatlas.api.service;

import com.codeatlas.api.dto.FileDtos;
import com.codeatlas.api.dto.GraphDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.exception.BadRequestException;
import com.codeatlas.api.exception.ResourceNotFoundException;
import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.DependencyEntity;
import com.codeatlas.api.persistence.entity.SccGroupEntity;
import com.codeatlas.api.persistence.entity.SourceFileEntity;
import com.codeatlas.api.persistence.repository.AnalysisIssueRepository;
import com.codeatlas.api.persistence.repository.DependencyRepository;
import com.codeatlas.api.persistence.repository.SccGroupRepository;
import com.codeatlas.api.persistence.repository.SourceFileRepository;
import com.codeatlas.core.algorithm.BfsTraversal;
import com.codeatlas.core.algorithm.ImpactAnalysisResult;
import com.codeatlas.core.algorithm.ImpactAnalyzer;
import com.codeatlas.core.algorithm.TopologicalOrderResult;
import com.codeatlas.core.algorithm.TopologicalSorter;
import com.codeatlas.core.algorithm.TraversalDirection;
import com.codeatlas.core.graph.DependencyEdge;
import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.FileNode;
import com.codeatlas.core.graph.ResolutionStatus;
import com.codeatlas.core.resolver.ParseStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Query and graph-algorithm service over completed analysis snapshots.
 * Reconstructs the pure-Java {@link DependencyGraph} on demand for impact analysis,
 * topological ordering, and focus-node neighborhood filtering.
 */
@Service
@Transactional(readOnly = true)
public class AnalysisQueryService {

    private final AnalysisService analysisService;
    private final SourceFileRepository sourceFileRepository;
    private final DependencyRepository dependencyRepository;
    private final SccGroupRepository sccGroupRepository;
    private final AnalysisIssueRepository issueRepository;

    public AnalysisQueryService(
            AnalysisService analysisService,
            SourceFileRepository sourceFileRepository,
            DependencyRepository dependencyRepository,
            SccGroupRepository sccGroupRepository,
            AnalysisIssueRepository issueRepository
    ) {
        this.analysisService = analysisService;
        this.sourceFileRepository = sourceFileRepository;
        this.dependencyRepository = dependencyRepository;
        this.sccGroupRepository = sccGroupRepository;
        this.issueRepository = issueRepository;
    }

    public PageResponse<FileDtos.SourceFileSummaryResponse> listFiles(
            UUID analysisId,
            String query,
            String folder,
            ParseStatus parseStatus,
            Boolean inCycle,
            String extension,
            String sortBy,
            int page,
            int size
    ) {
        analysisService.requireCompletedAnalysis(analysisId);

        Specification<SourceFileEntity> spec = (root, cq, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("analysis").get("id"), analysisId));
            if (query != null && !query.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("relativePath")), "%" + query.trim().toLowerCase() + "%"));
            }
            if (folder != null && !folder.isBlank()) {
                predicates.add(cb.equal(root.get("folder"), folder.trim()));
            }
            if (parseStatus != null) {
                predicates.add(cb.equal(root.get("parseStatus"), parseStatus));
            }
            if (inCycle != null) {
                predicates.add(cb.equal(root.get("inCycle"), inCycle));
            }
            if (extension != null && !extension.isBlank()) {
                String ext = extension.trim().startsWith(".") ? extension.trim() : "." + extension.trim();
                predicates.add(cb.equal(cb.lower(root.get("extension")), ext.toLowerCase()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Sort sort = resolveFileSort(sortBy);
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200), sort);
        Page<FileDtos.SourceFileSummaryResponse> mapped = sourceFileRepository.findAll(spec, pageable)
                .map(AnalysisQueryService::toFileSummary);
        return PageResponse.from(mapped);
    }

    public FileDtos.SourceFileDetailResponse getFileDetail(UUID analysisId, UUID fileId) {
        analysisService.requireCompletedAnalysis(analysisId);
        SourceFileEntity file = requireFile(analysisId, fileId);
        List<FileDtos.IssueResponse> issues = issueRepository
                .findByAnalysisIdOrderBySeverityDescCreatedAtAsc(analysisId).stream()
                .filter(i -> file.getRelativePath().equals(i.getFilePath()))
                .map(i -> new FileDtos.IssueResponse(
                        i.getId(), i.getIssueType(), i.getSeverity(), i.getFilePath(),
                        i.getLineNumber(), i.getColumnNumber(), i.getMessage(), i.getCreatedAt()
                ))
                .toList();

        return new FileDtos.SourceFileDetailResponse(
                file.getId(),
                file.getRelativePath(),
                file.getFolder(),
                file.getFileName(),
                file.getLanguage(),
                file.getExtension(),
                file.getSizeBytes(),
                file.getLineCount(),
                file.getContentHash(),
                file.getParseStatus(),
                file.isInCycle(),
                file.getSccGroup() == null ? null : file.getSccGroup().getSccIndex(),
                file.getOutgoingCount(),
                file.getIncomingCount(),
                file.getUnresolvedCount(),
                file.getExports(),
                issues
        );
    }

    public List<FileDtos.DependencyRecordResponse> getOutgoingDependencies(UUID analysisId, UUID fileId) {
        analysisService.requireCompletedAnalysis(analysisId);
        requireFile(analysisId, fileId);
        return dependencyRepository
                .findByAnalysisIdAndSourceFileIdOrderBySourceLineAscSourceColumnAsc(analysisId, fileId).stream()
                .map(AnalysisQueryService::toDependencyRecord)
                .toList();
    }

    public List<FileDtos.DependencyRecordResponse> getIncomingDependents(UUID analysisId, UUID fileId) {
        analysisService.requireCompletedAnalysis(analysisId);
        requireFile(analysisId, fileId);
        return dependencyRepository
                .findByAnalysisIdAndTargetFileIdOrderBySourceLineAscSourceColumnAsc(analysisId, fileId).stream()
                .map(AnalysisQueryService::toDependencyRecord)
                .toList();
    }

    public GraphDtos.DependencyGraphResponse getGraph(
            UUID analysisId,
            String filter,
            String folder,
            UUID focusFileId,
            Integer depth,
            int maxNodes
    ) {
        analysisService.requireCompletedAnalysis(analysisId);
        List<SourceFileEntity> allFiles = sourceFileRepository.findByAnalysisIdOrderByRelativePathAsc(analysisId);
        List<DependencyEntity> resolvedDeps = dependencyRepository.findByAnalysisIdAndResolutionStatus(
                analysisId, ResolutionStatus.RESOLVED);

        Map<UUID, SourceFileEntity> fileById = new HashMap<>(allFiles.size());
        for (SourceFileEntity f : allFiles) {
            fileById.put(f.getId(), f);
        }

        // Determine active node set based on filter / folder / focus neighborhood.
        Set<UUID> selectedIds = new LinkedHashSet<>();
        String normalizedFilter = filter == null ? "ALL" : filter.trim().toUpperCase();

        if (focusFileId != null) {
            if (!fileById.containsKey(focusFileId)) {
                throw new ResourceNotFoundException("Focus file not found in analysis: " + focusFileId);
            }
            int hopLimit = depth == null ? 2 : Math.min(Math.max(1, depth), 5);
            DependencyGraph graph = buildGraph(allFiles, resolvedDeps);
            String focusKey = focusFileId.toString();
            selectedIds.add(focusFileId);
            BfsTraversal.traverse(graph, focusKey, TraversalDirection.FORWARD, hopLimit)
                    .distances().keySet().forEach(id -> selectedIds.add(UUID.fromString(id)));
            BfsTraversal.traverse(graph, focusKey, TraversalDirection.REVERSE, hopLimit)
                    .distances().keySet().forEach(id -> selectedIds.add(UUID.fromString(id)));
        } else {
            for (SourceFileEntity f : allFiles) {
                boolean matchesFilter = switch (normalizedFilter) {
                    case "CYCLES_ONLY" -> f.isInCycle();
                    case "UNRESOLVED_ONLY" -> f.getUnresolvedCount() > 0;
                    default -> true;
                };
                boolean matchesFolder = folder == null || folder.isBlank()
                        || f.getFolder().equals(folder.trim())
                        || f.getFolder().startsWith(folder.trim() + "/");
                if (matchesFilter && matchesFolder) {
                    selectedIds.add(f.getId());
                }
            }
        }

        // For UNRESOLVED_ONLY filter, keep direct neighbors connected to unresolved nodes visible when compact
        int cap = Math.min(Math.max(1, maxNodes), 1000);
        boolean truncated = selectedIds.size() > cap;
        Set<UUID> finalNodeIds = new LinkedHashSet<>();
        for (UUID id : selectedIds) {
            if (finalNodeIds.size() >= cap) {
                break;
            }
            finalNodeIds.add(id);
        }

        List<GraphDtos.GraphNodeDto> nodes = new ArrayList<>(finalNodeIds.size());
        for (SourceFileEntity f : allFiles) {
            if (finalNodeIds.contains(f.getId())) {
                nodes.add(new GraphDtos.GraphNodeDto(
                        f.getId(),
                        f.getRelativePath(),
                        f.getFileName(),
                        f.getFolder(),
                        f.getExtension(),
                        f.getLanguage(),
                        f.getParseStatus(),
                        f.getOutgoingCount(),
                        f.getIncomingCount(),
                        f.getUnresolvedCount(),
                        f.isInCycle(),
                        f.getSccGroup() == null ? null : f.getSccGroup().getSccIndex(),
                        f.getLineCount()
                ));
            }
        }

        // Aggregate parallel import statements into a single visual edge per (source, target).
        Map<String, EdgeAccumulator> aggregatedEdges = new LinkedHashMap<>();
        int totalUniqueEdges = 0;
        Set<String> allUniqueEdgeKeys = new HashSet<>();

        for (DependencyEntity dep : resolvedDeps) {
            if (dep.getTargetFile() == null) {
                continue;
            }
            UUID srcId = dep.getSourceFile().getId();
            UUID tgtId = dep.getTargetFile().getId();
            String edgeKey = srcId + "->" + tgtId;
            if (allUniqueEdgeKeys.add(edgeKey)) {
                totalUniqueEdges++;
            }
            if (finalNodeIds.contains(srcId) && finalNodeIds.contains(tgtId)) {
                EdgeAccumulator acc = aggregatedEdges.computeIfAbsent(edgeKey,
                        k -> new EdgeAccumulator(edgeKey, srcId, tgtId, dep.getResolutionStatus()));
                acc.statementCount++;
                acc.kinds.add(dep.getDependencyType());
                acc.cycleEdge = acc.cycleEdge || dep.isCycleEdge();
            }
        }

        List<GraphDtos.GraphEdgeDto> edges = aggregatedEdges.values().stream()
                .map(acc -> new GraphDtos.GraphEdgeDto(
                        acc.id, acc.source, acc.target, acc.status,
                        acc.statementCount, List.copyOf(acc.kinds), acc.cycleEdge
                ))
                .toList();

        return new GraphDtos.DependencyGraphResponse(
                analysisId, truncated, allFiles.size(), totalUniqueEdges, nodes, edges
        );
    }

    public GraphDtos.ImpactAnalysisResponse analyzeImpact(UUID analysisId, GraphDtos.ImpactRequest request) {
        analysisService.requireCompletedAnalysis(analysisId);
        if (request == null || (request.fileId() == null && (request.relativePath() == null || request.relativePath().isBlank()))) {
            throw new BadRequestException("MISSING_TARGET_FILE", "Specify either fileId or relativePath.");
        }

        List<SourceFileEntity> allFiles = sourceFileRepository.findByAnalysisIdOrderByRelativePathAsc(analysisId);
        List<DependencyEntity> resolvedDeps = dependencyRepository.findByAnalysisIdAndResolutionStatus(
                analysisId, ResolutionStatus.RESOLVED);

        SourceFileEntity target = request.fileId() != null
                ? allFiles.stream().filter(f -> f.getId().equals(request.fileId())).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Target file not found: " + request.fileId()))
                : allFiles.stream().filter(f -> f.getRelativePath().equals(normalizeRelativePath(request.relativePath()))).findFirst()
                    .orElseThrow(() -> new ResourceNotFoundException("Target file not found: " + request.relativePath()));

        DependencyGraph graph = buildGraph(allFiles, resolvedDeps);
        ImpactAnalysisResult result = ImpactAnalyzer.analyze(graph, target.getId().toString(), request.maxDepth());

        Map<String, String> idToPath = new HashMap<>(allFiles.size());
        for (SourceFileEntity f : allFiles) {
            idToPath.put(f.getId().toString(), f.getRelativePath());
        }

        List<GraphDtos.DirectImpactedFileDto> direct = result.directDependents().stream()
                .map(item -> new GraphDtos.DirectImpactedFileDto(
                        UUID.fromString(item.nodeId()),
                        item.relativePath(),
                        item.folder(),
                        item.distance(),
                        item.importSpecifiers(),
                        item.dependencyKinds(),
                        item.shortestPath().stream().map(id -> idToPath.getOrDefault(id, id)).toList()
                ))
                .toList();

        List<GraphDtos.TransitiveImpactedFileDto> transitive = result.transitiveDependents().stream()
                .map(item -> new GraphDtos.TransitiveImpactedFileDto(
                        UUID.fromString(item.nodeId()),
                        item.relativePath(),
                        item.folder(),
                        item.distance(),
                        item.shortestPath().stream().map(id -> idToPath.getOrDefault(id, id)).toList()
                ))
                .toList();

        return new GraphDtos.ImpactAnalysisResponse(
                new GraphDtos.TargetFileRef(target.getId(), target.getRelativePath()),
                result.totalGraphFiles(),
                result.directDependentCount(),
                result.transitiveDependentCount(),
                result.totalAffectedCount(),
                result.affectedPercentage(),
                result.maxTraversalDepth(),
                result.affectedFolders(),
                target.isInCycle(),
                direct,
                transitive
        );
    }

    public GraphDtos.CyclesResponse getCycles(UUID analysisId) {
        AnalysisEntity analysis = analysisService.requireCompletedAnalysis(analysisId);
        List<SccGroupEntity> cyclicGroups = sccGroupRepository
                .findByAnalysisIdAndCyclicTrueOrderByMemberCountDescSccIndexAsc(analysisId);
        List<GraphDtos.SccComponentDto> groupDtos = mapSccGroups(analysisId, cyclicGroups);

        return new GraphDtos.CyclesResponse(
                analysisId,
                groupDtos.size(),
                analysis.getFilesInCyclesCount(),
                groupDtos.isEmpty(),
                groupDtos
        );
    }

    public List<GraphDtos.SccComponentDto> getComponents(UUID analysisId, boolean cyclicOnly) {
        analysisService.requireCompletedAnalysis(analysisId);
        List<SccGroupEntity> groups = cyclicOnly
                ? sccGroupRepository.findByAnalysisIdAndCyclicTrueOrderByMemberCountDescSccIndexAsc(analysisId)
                : sccGroupRepository.findByAnalysisIdOrderBySccIndexAsc(analysisId);
        return mapSccGroups(analysisId, groups);
    }

    public GraphDtos.TopologicalOrderResponse getTopologicalOrder(UUID analysisId) {
        analysisService.requireCompletedAnalysis(analysisId);
        List<SourceFileEntity> allFiles = sourceFileRepository.findByAnalysisIdOrderByRelativePathAsc(analysisId);
        List<DependencyEntity> resolvedDeps = dependencyRepository.findByAnalysisIdAndResolutionStatus(
                analysisId, ResolutionStatus.RESOLVED);

        Map<String, SourceFileEntity> byIdString = new HashMap<>(allFiles.size());
        for (SourceFileEntity f : allFiles) {
            byIdString.put(f.getId().toString(), f);
        }

        DependencyGraph graph = buildGraph(allFiles, resolvedDeps);
        TopologicalOrderResult topo = TopologicalSorter.sort(graph);

        List<GraphDtos.OrderedFileDto> ordered = new ArrayList<>(topo.orderedNodeIds().size());
        for (int i = 0; i < topo.orderedNodeIds().size(); i++) {
            SourceFileEntity file = byIdString.get(topo.orderedNodeIds().get(i));
            if (file != null) {
                ordered.add(new GraphDtos.OrderedFileDto(file.getId(), file.getRelativePath(), file.getFolder(), i));
            }
        }

        List<String> blockedPaths = topo.blockedNodeIds().stream()
                .map(id -> byIdString.get(id) == null ? id : byIdString.get(id).getRelativePath())
                .sorted()
                .toList();

        return new GraphDtos.TopologicalOrderResponse(
                analysisId,
                topo.available(),
                topo.acyclic(),
                topo.orderDirection(),
                topo.reason(),
                ordered,
                blockedPaths.size(),
                blockedPaths
        );
    }

    private List<GraphDtos.SccComponentDto> mapSccGroups(UUID analysisId, List<SccGroupEntity> groups) {
        List<SourceFileEntity> allFiles = sourceFileRepository.findByAnalysisIdOrderByRelativePathAsc(analysisId);
        Map<UUID, List<GraphDtos.SccMemberRef>> membersBySccId = new HashMap<>();
        for (SourceFileEntity f : allFiles) {
            if (f.getSccGroup() != null) {
                membersBySccId.computeIfAbsent(f.getSccGroup().getId(), k -> new ArrayList<>())
                        .add(new GraphDtos.SccMemberRef(f.getId(), f.getRelativePath()));
            }
        }

        return groups.stream()
                .map(g -> new GraphDtos.SccComponentDto(
                        g.getId(),
                        g.getSccIndex(),
                        g.isCyclic(),
                        g.isSelfLoop(),
                        g.getMemberCount(),
                        membersBySccId.getOrDefault(g.getId(), List.of()).stream()
                                .sorted(Comparator.comparing(GraphDtos.SccMemberRef::relativePath))
                                .toList(),
                        g.getRepresentativeCycle()
                ))
                .toList();
    }

    static DependencyGraph buildGraph(List<SourceFileEntity> files, List<DependencyEntity> resolvedDeps) {
        DependencyGraph.Builder builder = DependencyGraph.builder();
        for (SourceFileEntity f : files) {
            builder.addNode(new FileNode(
                    f.getId().toString(),
                    f.getRelativePath(),
                    f.getFolder(),
                    f.getLanguage(),
                    f.getExtension(),
                    f.getSizeBytes(),
                    f.getLineCount()
            ));
        }
        for (DependencyEntity dep : resolvedDeps) {
            if (dep.getTargetFile() != null && dep.getResolutionStatus() == ResolutionStatus.RESOLVED) {
                builder.addEdge(new DependencyEdge(
                        dep.getSourceFile().getId().toString(),
                        dep.getTargetFile().getId().toString(),
                        dep.getOriginalSpecifier(),
                        dep.getDependencyType(),
                        dep.isTypeOnly(),
                        dep.getSourceLine(),
                        dep.getSourceColumn()
                ));
            }
        }
        return builder.build();
    }

    private SourceFileEntity requireFile(UUID analysisId, UUID fileId) {
        return sourceFileRepository.findByAnalysisIdAndId(analysisId, fileId)
                .orElseThrow(() -> new ResourceNotFoundException("Source file not found in analysis: " + fileId));
    }

    private static Sort resolveFileSort(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "relativePath");
        }
        return switch (sortBy) {
            case "incoming_desc" -> Sort.by(Sort.Direction.DESC, "incomingCount").and(Sort.by("relativePath"));
            case "outgoing_desc" -> Sort.by(Sort.Direction.DESC, "outgoingCount").and(Sort.by("relativePath"));
            case "lines_desc" -> Sort.by(Sort.Direction.DESC, "lineCount").and(Sort.by("relativePath"));
            case "path_desc" -> Sort.by(Sort.Direction.DESC, "relativePath");
            default -> Sort.by(Sort.Direction.ASC, "relativePath");
        };
    }

    private static String normalizeRelativePath(String raw) {
        String normalized = raw.trim().replace('\\', '/');
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        return normalized;
    }

    private static FileDtos.SourceFileSummaryResponse toFileSummary(SourceFileEntity f) {
        return new FileDtos.SourceFileSummaryResponse(
                f.getId(),
                f.getRelativePath(),
                f.getFolder(),
                f.getFileName(),
                f.getLanguage(),
                f.getExtension(),
                f.getSizeBytes(),
                f.getLineCount(),
                f.getParseStatus(),
                f.isInCycle(),
                f.getSccGroup() == null ? null : f.getSccGroup().getSccIndex(),
                f.getOutgoingCount(),
                f.getIncomingCount(),
                f.getUnresolvedCount()
        );
    }

    private static FileDtos.DependencyRecordResponse toDependencyRecord(DependencyEntity d) {
        return new FileDtos.DependencyRecordResponse(
                d.getId(),
                d.getSourceFile().getId(),
                d.getSourceFile().getRelativePath(),
                d.getTargetFile() == null ? null : d.getTargetFile().getId(),
                d.getTargetFile() == null ? null : d.getTargetFile().getRelativePath(),
                d.getOriginalSpecifier(),
                d.getDependencyType(),
                d.getResolutionStatus(),
                d.isTypeOnly(),
                d.getSourceLine(),
                d.getSourceColumn(),
                d.isCycleEdge()
        );
    }

    private static final class EdgeAccumulator {
        final String id;
        final UUID source;
        final UUID target;
        final ResolutionStatus status;
        int statementCount = 0;
        final Set<DependencyKind> kinds = new LinkedHashSet<>();
        boolean cycleEdge = false;

        EdgeAccumulator(String id, UUID source, UUID target, ResolutionStatus status) {
            this.id = id;
            this.source = source;
            this.target = target;
            this.status = status;
        }
    }
}
