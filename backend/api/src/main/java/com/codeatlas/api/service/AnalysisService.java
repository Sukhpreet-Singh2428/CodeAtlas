package com.codeatlas.api.service;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.FileDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.exception.BadRequestException;
import com.codeatlas.api.exception.ConflictException;
import com.codeatlas.api.exception.ResourceNotFoundException;
import com.codeatlas.api.ingestion.TempWorkspaceManager;
import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisStageEventEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.IssueSeverity;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.entity.SourceFileEntity;
import com.codeatlas.api.persistence.repository.AnalysisIssueRepository;
import com.codeatlas.api.persistence.repository.AnalysisRepository;
import com.codeatlas.api.persistence.repository.AnalysisStageEventRepository;
import com.codeatlas.api.persistence.repository.SourceFileRepository;
import com.codeatlas.api.persistence.service.SnapshotPersistenceService;
import com.codeatlas.api.pipeline.AnalysisJobRequest;
import com.codeatlas.api.pipeline.AnalysisPipelineService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AnalysisService {

    private final ProjectService projectService;
    private final WorkspaceService workspaceService;
    private final AnalysisRepository analysisRepository;
    private final AnalysisStageEventRepository stageEventRepository;
    private final SourceFileRepository sourceFileRepository;
    private final AnalysisIssueRepository issueRepository;
    private final SnapshotPersistenceService snapshotPersistenceService;
    private final AnalysisPipelineService pipelineService;
    private final TempWorkspaceManager workspaceManager;

    public AnalysisService(
            ProjectService projectService,
            WorkspaceService workspaceService,
            AnalysisRepository analysisRepository,
            AnalysisStageEventRepository stageEventRepository,
            SourceFileRepository sourceFileRepository,
            AnalysisIssueRepository issueRepository,
            SnapshotPersistenceService snapshotPersistenceService,
            AnalysisPipelineService pipelineService,
            TempWorkspaceManager workspaceManager
    ) {
        this.projectService = projectService;
        this.workspaceService = workspaceService;
        this.analysisRepository = analysisRepository;
        this.stageEventRepository = stageEventRepository;
        this.sourceFileRepository = sourceFileRepository;
        this.issueRepository = issueRepository;
        this.snapshotPersistenceService = snapshotPersistenceService;
        this.pipelineService = pipelineService;
        this.workspaceManager = workspaceManager;
    }

    @Transactional
    public AnalysisDtos.AnalysisDetailResponse uploadAndEnqueue(
            UUID projectId,
            MultipartFile file,
            String ignoredDirsCsv,
            String ignoredPatternsCsv
    ) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("EMPTY_UPLOAD", "Please upload a non-empty .zip archive.");
        }
        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        if (!originalFilename.toLowerCase().endsWith(".zip")) {
            throw new BadRequestException("INVALID_FILE_EXTENSION", "Only .zip source archives are supported.");
        }

        ProjectEntity project = projectService.requireProject(projectId);
        AnalysisDtos.WorkspaceSettingsDto settings = workspaceService.getSettings();

        Path stagedArchive = null;
        try {
            stagedArchive = workspaceManager.createStagedArchivePath(UUID.randomUUID());
            Files.copy(file.getInputStream(), stagedArchive, StandardCopyOption.REPLACE_EXISTING);

            long archiveSize = Files.size(stagedArchive);
            AnalysisEntity analysis = snapshotPersistenceService.createQueuedAnalysis(project, originalFilename, archiveSize);

            Set<String> ignoredDirs = (ignoredDirsCsv != null && !ignoredDirsCsv.isBlank())
                    ? Set.copyOf(WorkspaceService.splitCsv(ignoredDirsCsv))
                    : Set.copyOf(settings.ignoredDirectories());
            List<String> ignoredPatterns = (ignoredPatternsCsv != null && !ignoredPatternsCsv.isBlank())
                    ? WorkspaceService.splitCsv(ignoredPatternsCsv)
                    : settings.ignoredFilePatterns();

            pipelineService.enqueueAfterCommit(new AnalysisJobRequest(
                    analysis.getId(),
                    stagedArchive,
                    ignoredDirs,
                    ignoredPatterns,
                    Set.copyOf(settings.supportedExtensions())
            ));

            List<AnalysisStageEventEntity> events = stageEventRepository.findByAnalysisId(analysis.getId());
            return toDetailResponse(analysis, project.getName(), events);
        } catch (IOException ex) {
            workspaceManager.deleteQuietly(stagedArchive);
            throw new IllegalStateException("Failed to stage uploaded archive.", ex);
        } catch (RuntimeException ex) {
            workspaceManager.deleteQuietly(stagedArchive);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<AnalysisDtos.AnalysisDetailResponse> listByProject(UUID projectId, int page, int size) {
        ProjectEntity project = projectService.requireProject(projectId);
        PageRequest pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100));
        Page<AnalysisEntity> analyses = analysisRepository.findByProjectIdOrderByCreatedAtDesc(projectId, pageable);
        return PageResponse.from(analyses.map(a -> toDetailResponse(a, project.getName(), List.of())));
    }

    @Transactional(readOnly = true)
    public AnalysisDtos.AnalysisDetailResponse getDetail(UUID analysisId) {
        AnalysisEntity analysis = requireAnalysis(analysisId);
        List<AnalysisStageEventEntity> events = stageEventRepository.findByAnalysisId(analysisId);
        return toDetailResponse(analysis, analysis.getProject().getName(), events);
    }

    @Transactional(readOnly = true)
    public AnalysisDtos.AnalysisSummaryResponse getSummary(UUID analysisId) {
        AnalysisEntity analysis = requireCompletedAnalysis(analysisId);
        List<SourceFileEntity> files = sourceFileRepository.findByAnalysisIdOrderByRelativePathAsc(analysisId);

        Map<String, Long> languageCounts = new LinkedHashMap<>();
        for (SourceFileEntity file : files) {
            String key = file.getExtension().replaceFirst("^\\.", "").toLowerCase();
            languageCounts.merge(key, 1L, Long::sum);
        }

        double avgImports = files.isEmpty()
                ? 0.0
                : Math.round((analysis.getResolvedDependencies() * 100.0) / files.size()) / 100.0;

        AnalysisDtos.TopFileMetric highestFanIn = sourceFileRepository
                .findFirstByAnalysisIdOrderByIncomingCountDescRelativePathAsc(analysisId)
                .map(f -> new AnalysisDtos.TopFileMetric(f.getId(), f.getRelativePath(), f.getIncomingCount()))
                .orElse(null);

        long warnings = issueRepository.countByAnalysisIdAndSeverity(analysisId, IssueSeverity.WARNING);
        long errors = issueRepository.countByAnalysisIdAndSeverity(analysisId, IssueSeverity.ERROR);

        return new AnalysisDtos.AnalysisSummaryResponse(
                analysis.getId(),
                analysis.getProject().getId(),
                analysis.getProject().getName(),
                analysis.getSnapshotNumber(),
                analysis.getStatus(),
                analysis.getDurationMs(),
                analysis.getCompletedAt(),
                analysis.getTotalFiles(),
                analysis.getParsedFiles(),
                analysis.getWarningFiles(),
                analysis.getFailedFiles(),
                languageCounts,
                analysis.getTotalDependencies(),
                analysis.getResolvedDependencies(),
                analysis.getExternalDependencies(),
                analysis.getUnresolvedDependencies(),
                analysis.getUnsupportedDynamicDependencies(),
                avgImports,
                analysis.getSccCount(),
                analysis.getCircularGroupCount(),
                analysis.getFilesInCyclesCount(),
                analysis.getAcyclic(),
                highestFanIn,
                new AnalysisDtos.IssuesSummary(warnings, errors)
        );
    }

    @Transactional(readOnly = true)
    public List<FileDtos.IssueResponse> getIssues(UUID analysisId) {
        requireAnalysis(analysisId);
        return issueRepository.findByAnalysisIdOrderBySeverityDescCreatedAtAsc(analysisId).stream()
                .map(i -> new FileDtos.IssueResponse(
                        i.getId(), i.getIssueType(), i.getSeverity(), i.getFilePath(),
                        i.getLineNumber(), i.getColumnNumber(), i.getMessage(), i.getCreatedAt()
                ))
                .toList();
    }

    public AnalysisEntity requireAnalysis(UUID analysisId) {
        return analysisRepository.findById(analysisId)
                .orElseThrow(() -> new ResourceNotFoundException("Analysis not found: " + analysisId));
    }

    public AnalysisEntity requireCompletedAnalysis(UUID analysisId) {
        AnalysisEntity analysis = requireAnalysis(analysisId);
        if (analysis.getStatus() == AnalysisStatus.QUEUED || analysis.getStatus() == AnalysisStatus.RUNNING) {
            throw new ConflictException("ANALYSIS_IN_PROGRESS",
                    "Analysis is still " + analysis.getStatus() + ". Results are available once complete.");
        }
        if (analysis.getStatus() == AnalysisStatus.FAILED) {
            throw new ConflictException("ANALYSIS_FAILED",
                    "Analysis failed and has no graph snapshot: " + analysis.getErrorMessage());
        }
        return analysis;
    }

    static AnalysisDtos.AnalysisDetailResponse toDetailResponse(
            AnalysisEntity analysis,
            String projectName,
            List<AnalysisStageEventEntity> events
    ) {
        List<AnalysisDtos.StageEventResponse> stageResponses = events.stream()
                .sorted(Comparator.comparingInt(e -> e.getStage().getOrder()))
                .map(e -> new AnalysisDtos.StageEventResponse(
                        e.getStage(),
                        e.getStage().getLabel(),
                        e.getStatus(),
                        e.getDurationMs(),
                        e.getDetail()
                ))
                .toList();

        PipelineStage stage = analysis.getCurrentStage();
        return new AnalysisDtos.AnalysisDetailResponse(
                analysis.getId(),
                analysis.getProject().getId(),
                projectName,
                analysis.getSnapshotNumber(),
                analysis.getStatus(),
                stage,
                analysis.getArchiveFilename(),
                analysis.getArchiveSizeBytes(),
                analysis.getProcessedFiles(),
                analysis.getTotalFiles(),
                analysis.getParsedFiles(),
                analysis.getWarningFiles(),
                analysis.getFailedFiles(),
                analysis.getTotalDependencies(),
                analysis.getResolvedDependencies(),
                analysis.getExternalDependencies(),
                analysis.getUnresolvedDependencies(),
                analysis.getUnsupportedDynamicDependencies(),
                analysis.getSccCount(),
                analysis.getCircularGroupCount(),
                analysis.getFilesInCyclesCount(),
                analysis.getAcyclic(),
                analysis.getDurationMs(),
                analysis.getErrorMessage(),
                stageResponses,
                analysis.getStartedAt(),
                analysis.getCompletedAt(),
                analysis.getCreatedAt()
        );
    }

    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "project.zip";
        }
        String base = raw.replace('\\', '/');
        int lastSlash = base.lastIndexOf('/');
        return lastSlash >= 0 ? base.substring(lastSlash + 1) : base;
    }
}
