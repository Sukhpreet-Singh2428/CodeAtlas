package com.codeatlas.api.service;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.ProjectDtos;
import com.codeatlas.api.exception.ResourceNotFoundException;
import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.entity.WorkspaceSettingsEntity;
import com.codeatlas.api.persistence.repository.AnalysisRepository;
import com.codeatlas.api.persistence.repository.ProjectRepository;
import com.codeatlas.api.persistence.repository.WorkspaceSettingsRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class WorkspaceService {

    private final ProjectRepository projectRepository;
    private final AnalysisRepository analysisRepository;
    private final WorkspaceSettingsRepository settingsRepository;

    public WorkspaceService(
            ProjectRepository projectRepository,
            AnalysisRepository analysisRepository,
            WorkspaceSettingsRepository settingsRepository
    ) {
        this.projectRepository = projectRepository;
        this.analysisRepository = analysisRepository;
        this.settingsRepository = settingsRepository;
    }

    @Transactional(readOnly = true)
    public AnalysisDtos.WorkspaceOverviewResponse getOverview() {
        List<ProjectEntity> allProjects = projectRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
        long analyzedFiles = 0;
        long dependencyEdges = 0;
        long circularDeps = 0;
        long cleanFiles = 0;

        List<ProjectDtos.ProjectResponse> recentProjects = new ArrayList<>();
        for (ProjectEntity project : allProjects) {
            AnalysisEntity latest = analysisRepository
                    .findFirstByProjectIdOrderBySnapshotNumberDesc(project.getId())
                    .orElse(null);

            if (latest != null && isCompleted(latest.getStatus())) {
                analyzedFiles += latest.getTotalFiles();
                dependencyEdges += latest.getResolvedDependencies();
                circularDeps += latest.getCircularGroupCount();
                cleanFiles += latest.getParsedFiles();
            }

            if (recentProjects.size() < 8) {
                recentProjects.add(ProjectService.toResponse(project, latest));
            }
        }

        double cleanRate = analyzedFiles == 0
                ? 100.0
                : Math.round((cleanFiles * 1000.0) / analyzedFiles) / 10.0;

        List<AnalysisDtos.ActivityItem> activity = analysisRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(a -> {
                    String severity = switch (a.getStatus()) {
                        case FAILED -> "ERROR";
                        case COMPLETED_WITH_WARNINGS -> "WARNING";
                        case COMPLETED -> "SUCCESS";
                        default -> "INFO";
                    };
                    String message = switch (a.getStatus()) {
                        case COMPLETED -> "Snapshot #" + a.getSnapshotNumber() + " completed for " + a.getProject().getName();
                        case COMPLETED_WITH_WARNINGS -> "Snapshot #" + a.getSnapshotNumber() + " completed with warnings for " + a.getProject().getName();
                        case FAILED -> "Snapshot #" + a.getSnapshotNumber() + " failed for " + a.getProject().getName();
                        case RUNNING -> "Snapshot #" + a.getSnapshotNumber() + " running for " + a.getProject().getName();
                        case QUEUED -> "Snapshot #" + a.getSnapshotNumber() + " queued for " + a.getProject().getName();
                    };
                    return new AnalysisDtos.ActivityItem(
                            a.getStatus().name(),
                            severity,
                            message,
                            a.getProject().getId(),
                            a.getId(),
                            a.getCompletedAt() != null ? a.getCompletedAt() : a.getCreatedAt()
                    );
                })
                .toList();

        return new AnalysisDtos.WorkspaceOverviewResponse(
                allProjects.size(),
                analyzedFiles,
                dependencyEdges,
                circularDeps,
                cleanRate,
                recentProjects,
                activity
        );
    }

    @Transactional(readOnly = true)
    public AnalysisDtos.WorkspaceSettingsDto getSettings() {
        WorkspaceSettingsEntity entity = settingsRepository.findById(WorkspaceSettingsEntity.SINGLETON_ID)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace settings row is missing."));
        return toSettingsDto(entity);
    }

    @Transactional
    public AnalysisDtos.WorkspaceSettingsDto updateSettings(AnalysisDtos.UpdateWorkspaceSettingsRequest request) {
        WorkspaceSettingsEntity entity = settingsRepository.findById(WorkspaceSettingsEntity.SINGLETON_ID)
                .orElseThrow(() -> new ResourceNotFoundException("Workspace settings row is missing."));
        entity.setIgnoredDirectories(joinCsv(request.ignoredDirectories()));
        entity.setIgnoredFilePatterns(joinCsv(request.ignoredFilePatterns()));
        entity.setSupportedExtensions(joinCsv(request.supportedExtensions()));
        entity.setMaxArchiveSizeMb(request.maxArchiveSizeMb());
        return toSettingsDto(settingsRepository.save(entity));
    }

    static AnalysisDtos.WorkspaceSettingsDto toSettingsDto(WorkspaceSettingsEntity entity) {
        return new AnalysisDtos.WorkspaceSettingsDto(
                splitCsv(entity.getIgnoredDirectories()),
                splitCsv(entity.getIgnoredFilePatterns()),
                splitCsv(entity.getSupportedExtensions()),
                entity.getMaxArchiveSizeMb(),
                entity.getUpdatedAt()
        );
    }

    static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String joinCsv(List<String> items) {
        return items.stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.joining(","));
    }

    private static boolean isCompleted(AnalysisStatus status) {
        return status == AnalysisStatus.COMPLETED || status == AnalysisStatus.COMPLETED_WITH_WARNINGS;
    }

    // Utility retained for future pagination extensions
    PageRequest defaultPage() {
        return PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
    }
}
