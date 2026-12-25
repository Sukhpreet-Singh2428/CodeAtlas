package com.codeatlas.api.dto;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;
import com.codeatlas.core.resolver.ParseStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.util.List;
import java.util.UUID;

public final class GraphDtos {

    private GraphDtos() {
    }

    public record GraphNodeDto(
            UUID id,
            String relativePath,
            String fileName,
            String folder,
            String extension,
            String language,
            ParseStatus parseStatus,
            int outgoingCount,
            int incomingCount,
            int unresolvedCount,
            boolean inCycle,
            Integer sccIndex,
            int lineCount
    ) {
    }

    public record GraphEdgeDto(
            String id,
            UUID source,
            UUID target,
            ResolutionStatus resolutionStatus,
            int statementCount,
            List<DependencyKind> kinds,
            boolean cycleEdge
    ) {
    }

    public record DependencyGraphResponse(
            UUID analysisId,
            boolean truncated,
            int totalGraphNodes,
            int totalGraphEdges,
            List<GraphNodeDto> nodes,
            List<GraphEdgeDto> edges
    ) {
    }

    public record ImpactRequest(
            UUID fileId,
            String relativePath,
            @Min(value = 1, message = "maxDepth must be at least 1.")
            @Max(value = 50, message = "maxDepth must not exceed 50.")
            Integer maxDepth
    ) {
    }

    public record TargetFileRef(
            UUID id,
            String relativePath
    ) {
    }

    public record DirectImpactedFileDto(
            UUID fileId,
            String relativePath,
            String folder,
            int distance,
            List<String> importSpecifiers,
            List<DependencyKind> dependencyKinds,
            List<String> shortestPath
    ) {
    }

    public record TransitiveImpactedFileDto(
            UUID fileId,
            String relativePath,
            String folder,
            int distance,
            List<String> shortestPath
    ) {
    }

    public record ImpactAnalysisResponse(
            TargetFileRef targetFile,
            int totalGraphFiles,
            int directDependentCount,
            int transitiveDependentCount,
            int totalAffectedCount,
            double affectedPercentage,
            int maxTraversalDepth,
            List<String> affectedFolders,
            boolean inCycle,
            List<DirectImpactedFileDto> directDependents,
            List<TransitiveImpactedFileDto> transitiveDependents
    ) {
    }

    public record SccMemberRef(
            UUID id,
            String relativePath
    ) {
    }

    public record SccComponentDto(
            UUID id,
            int sccIndex,
            boolean cyclic,
            boolean selfLoop,
            int memberCount,
            List<SccMemberRef> members,
            List<String> representativeCycle
    ) {
    }

    public record CyclesResponse(
            UUID analysisId,
            int circularGroupCount,
            int filesInCyclesCount,
            boolean isAcyclic,
            List<SccComponentDto> groups
    ) {
    }

    public record OrderedFileDto(
            UUID id,
            String relativePath,
            String folder,
            int orderIndex
    ) {
    }

    public record TopologicalOrderResponse(
            UUID analysisId,
            boolean available,
            boolean isAcyclic,
            String orderDirection,
            String reason,
            List<OrderedFileDto> orderedFiles,
            int blockedFileCount,
            List<String> blockedFilePaths
    ) {
    }
}
