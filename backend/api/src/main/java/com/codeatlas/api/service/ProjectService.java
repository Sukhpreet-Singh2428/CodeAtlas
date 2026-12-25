package com.codeatlas.api.service;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.dto.ProjectDtos;
import com.codeatlas.api.exception.ConflictException;
import com.codeatlas.api.exception.ResourceNotFoundException;
import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.repository.AnalysisRepository;
import com.codeatlas.api.persistence.repository.ProjectRepository;
import com.codeatlas.api.persistence.service.SnapshotPersistenceService;
import com.codeatlas.api.pipeline.AnalysisJobRequest;
import com.codeatlas.api.pipeline.AnalysisPipelineService;
import com.codeatlas.api.pipeline.SampleProjectService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final AnalysisRepository analysisRepository;
    private final SnapshotPersistenceService snapshotPersistenceService;
    private final AnalysisPipelineService pipelineService;
    private final SampleProjectService sampleProjectService;
    private final WorkspaceService workspaceService;

    public ProjectService(
            ProjectRepository projectRepository,
            AnalysisRepository analysisRepository,
            SnapshotPersistenceService snapshotPersistenceService,
            AnalysisPipelineService pipelineService,
            SampleProjectService sampleProjectService,
            WorkspaceService workspaceService
    ) {
        this.projectRepository = projectRepository;
        this.analysisRepository = analysisRepository;
        this.snapshotPersistenceService = snapshotPersistenceService;
        this.pipelineService = pipelineService;
        this.sampleProjectService = sampleProjectService;
        this.workspaceService = workspaceService;
    }

    @Transactional
    public ProjectDtos.ProjectResponse create(ProjectDtos.CreateProjectRequest request) {
        String trimmedName = request.name().trim();
        if (projectRepository.existsByNameIgnoreCase(trimmedName)) {
            throw new ConflictException("DUPLICATE_PROJECT_NAME",
                    "A project named '" + trimmedName + "' already exists.");
        }
        String description = request.description() == null ? null : request.description().trim();
        ProjectEntity saved = projectRepository.save(new ProjectEntity(UUID.randomUUID(), trimmedName, description));
        return toResponse(saved, null);
    }

    @Transactional(readOnly = true)
    public PageResponse<ProjectDtos.ProjectResponse> list(String query, int page, int size) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Page<ProjectEntity> entityPage = (query == null || query.isBlank())
                ? projectRepository.findAll(pageable)
                : projectRepository.findByNameContainingIgnoreCase(query.trim(), pageable);

        Page<ProjectDtos.ProjectResponse> mapped = entityPage.map(project -> {
            AnalysisEntity latest = analysisRepository
                    .findFirstByProjectIdOrderBySnapshotNumberDesc(project.getId())
                    .orElse(null);
            return toResponse(project, latest);
        });
        return PageResponse.from(mapped);
    }

    @Transactional(readOnly = true)
    public ProjectDtos.ProjectResponse getById(UUID projectId) {
        ProjectEntity project = requireProject(projectId);
        AnalysisEntity latest = analysisRepository
                .findFirstByProjectIdOrderBySnapshotNumberDesc(projectId)
                .orElse(null);
        return toResponse(project, latest);
    }

    @Transactional
    public void delete(UUID projectId) {
        if (!projectRepository.existsById(projectId)) {
            throw new ResourceNotFoundException("Project not found: " + projectId);
        }
        projectRepository.deleteById(projectId);
    }

    @Transactional
    public AnalysisDtos.AnalysisDetailResponse createAndAnalyzeSampleProject() {
        String baseName = SampleProjectService.SAMPLE_PROJECT_NAME;
        ProjectEntity project = projectRepository.findByNameContainingIgnoreCase(baseName, PageRequest.of(0, 10))
                .getContent().stream()
                .filter(p -> p.getName().equalsIgnoreCase(baseName))
                .findFirst()
                .orElseGet(() -> projectRepository.save(new ProjectEntity(
                        UUID.randomUUID(), baseName, SampleProjectService.SAMPLE_PROJECT_DESCRIPTION)));

        UUID tempId = UUID.randomUUID();
        Path stagedZip;
        long archiveSize;
        try {
            stagedZip = sampleProjectService.stageSampleArchive(tempId);
            archiveSize = Files.size(stagedZip);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to stage bundled sample project archive.", ex);
        }

        AnalysisEntity analysis = snapshotPersistenceService.createQueuedAnalysis(
                project, SampleProjectService.SAMPLE_PROJECT_NAME + ".zip", archiveSize);

        AnalysisDtos.WorkspaceSettingsDto settings = workspaceService.getSettings();
        pipelineService.enqueueAfterCommit(new AnalysisJobRequest(
                analysis.getId(),
                stagedZip,
                Set.copyOf(settings.ignoredDirectories()),
                List.of(), // Analyze full sample fixture including legacyParser.ts
                Set.copyOf(settings.supportedExtensions())
        ));

        return AnalysisService.toDetailResponse(analysis, project.getName(), List.of());
    }

    public ProjectEntity requireProject(UUID projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found: " + projectId));
    }

    static ProjectDtos.ProjectResponse toResponse(ProjectEntity project, AnalysisEntity latest) {
        ProjectDtos.AnalysisMiniSummary mini = latest == null ? null : new ProjectDtos.AnalysisMiniSummary(
                latest.getId(),
                latest.getSnapshotNumber(),
                latest.getStatus(),
                latest.getTotalFiles(),
                latest.getResolvedDependencies(),
                latest.getCircularGroupCount(),
                latest.getWarningFiles(),
                latest.getDurationMs(),
                latest.getCompletedAt(),
                latest.getCreatedAt()
        );
        return new ProjectDtos.ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getCreatedAt(),
                project.getUpdatedAt(),
                mini
        );
    }
}
