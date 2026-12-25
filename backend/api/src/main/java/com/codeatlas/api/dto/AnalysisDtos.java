package com.codeatlas.api.dto;

import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.entity.StageStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class AnalysisDtos {

    private AnalysisDtos() {
    }

    public record StageEventResponse(
            PipelineStage stage,
            String label,
            StageStatus status,
            Long durationMs,
            String detail
    ) {
    }

    public record AnalysisDetailResponse(
            UUID id,
            UUID projectId,
            String projectName,
            int snapshotNumber,
            AnalysisStatus status,
            PipelineStage currentStage,
            String archiveFilename,
            long archiveSizeBytes,
            int processedFiles,
            int totalFiles,
            int parsedFiles,
            int warningFiles,
            int failedFiles,
            int totalDependencies,
            int resolvedDependencies,
            int externalDependencies,
            int unresolvedDependencies,
            int unsupportedDynamicDependencies,
            int sccCount,
            int circularGroupCount,
            int filesInCyclesCount,
            Boolean isAcyclic,
            Long durationMs,
            String errorMessage,
            List<StageEventResponse> stages,
            Instant startedAt,
            Instant completedAt,
            Instant createdAt
    ) {
    }

    public record TopFileMetric(
            UUID fileId,
            String relativePath,
            int dependentCount
    ) {
    }

    public record IssuesSummary(
            long warnings,
            long errors
    ) {
    }

    public record AnalysisSummaryResponse(
            UUID analysisId,
            UUID projectId,
            String projectName,
            int snapshotNumber,
            AnalysisStatus status,
            Long durationMs,
            Instant completedAt,
            int totalFiles,
            int parsedFiles,
            int warningFiles,
            int failedFiles,
            Map<String, Long> languageCounts,
            int totalDependencies,
            int resolvedDependencies,
            int externalDependencies,
            int unresolvedDependencies,
            int unsupportedDynamicDependencies,
            double avgImportsPerFile,
            int connectedGroupsCount,
            int circularGroupCount,
            int filesInCyclesCount,
            Boolean isAcyclic,
            TopFileMetric highestFanInFile,
            IssuesSummary issuesSummary
    ) {
    }

    public record ActivityItem(
            String type,
            String severity,
            String message,
            UUID projectId,
            UUID analysisId,
            Instant timestamp
    ) {
    }

    public record WorkspaceOverviewResponse(
            long totalProjects,
            long analyzedSourceFiles,
            long dependencyEdges,
            long circularDependencies,
            double cleanParseRate,
            List<ProjectDtos.ProjectResponse> recentProjects,
            List<ActivityItem> recentActivity
    ) {
    }

    public record WorkspaceSettingsDto(
            List<String> ignoredDirectories,
            List<String> ignoredFilePatterns,
            List<String> supportedExtensions,
            int maxArchiveSizeMb,
            Instant updatedAt
    ) {
    }

    public record UpdateWorkspaceSettingsRequest(
            @NotNull(message = "ignoredDirectories must not be null.")
            List<String> ignoredDirectories,

            @NotNull(message = "ignoredFilePatterns must not be null.")
            List<String> ignoredFilePatterns,

            @NotNull(message = "supportedExtensions must not be null.")
            List<String> supportedExtensions,

            @Min(value = 1, message = "maxArchiveSizeMb must be at least 1.")
            @Max(value = 500, message = "maxArchiveSizeMb must not exceed 500.")
            int maxArchiveSizeMb
    ) {
    }
}
