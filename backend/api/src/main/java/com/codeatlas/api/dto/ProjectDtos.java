package com.codeatlas.api.dto;

import com.codeatlas.api.persistence.entity.AnalysisStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ProjectDtos {

    private ProjectDtos() {
    }

    public record CreateProjectRequest(
            @NotBlank(message = "Project name is required.")
            @Size(min = 2, max = 80, message = "Project name must be between 2 and 80 characters.")
            String name,

            @Size(max = 500, message = "Description must not exceed 500 characters.")
            String description
    ) {
    }

    public record AnalysisMiniSummary(
            UUID id,
            int snapshotNumber,
            AnalysisStatus status,
            int totalFiles,
            int resolvedDependencies,
            int circularGroupCount,
            int warningFiles,
            Long durationMs,
            Instant completedAt,
            Instant createdAt
    ) {
    }

    public record ProjectResponse(
            UUID id,
            String name,
            String description,
            Instant createdAt,
            Instant updatedAt,
            AnalysisMiniSummary latestAnalysis
    ) {
    }
}
