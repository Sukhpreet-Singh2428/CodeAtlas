package com.codeatlas.api.persistence.service;

import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisIssueEntity;
import com.codeatlas.api.persistence.entity.AnalysisStageEventEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.DependencyEntity;
import com.codeatlas.api.persistence.entity.IssueSeverity;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.entity.SccGroupEntity;
import com.codeatlas.api.persistence.entity.SourceFileEntity;
import com.codeatlas.api.persistence.entity.StageStatus;
import com.codeatlas.api.persistence.repository.AnalysisIssueRepository;
import com.codeatlas.api.persistence.repository.AnalysisRepository;
import com.codeatlas.api.persistence.repository.AnalysisStageEventRepository;
import com.codeatlas.api.persistence.repository.DependencyRepository;
import com.codeatlas.api.persistence.repository.SccGroupRepository;
import com.codeatlas.api.persistence.repository.SourceFileRepository;
import com.codeatlas.core.algorithm.SccResult;
import com.codeatlas.core.algorithm.StronglyConnectedComponent;
import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.EdgeKey;
import com.codeatlas.core.graph.FileNode;
import com.codeatlas.core.resolver.GraphAssemblyResult;
import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedFileResult;
import com.codeatlas.core.resolver.ParsedIssue;
import com.codeatlas.core.resolver.ResolvedDependency;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Transactional persistence coordinator for analysis snapshots and stage progress events.
 *
 * <p>Uses short {@code REQUIRES_NEW} transactions for live stage transitions so polling
 * clients observe real-time progress, and a single atomic transaction for persisting the
 * finished snapshot graph.</p>
 */
@Service
public class SnapshotPersistenceService {

    private final AnalysisRepository analysisRepository;
    private final AnalysisStageEventRepository stageEventRepository;
    private final SccGroupRepository sccGroupRepository;
    private final SourceFileRepository sourceFileRepository;
    private final DependencyRepository dependencyRepository;
    private final AnalysisIssueRepository issueRepository;

    public SnapshotPersistenceService(
            AnalysisRepository analysisRepository,
            AnalysisStageEventRepository stageEventRepository,
            SccGroupRepository sccGroupRepository,
            SourceFileRepository sourceFileRepository,
            DependencyRepository dependencyRepository,
            AnalysisIssueRepository issueRepository
    ) {
        this.analysisRepository = analysisRepository;
        this.stageEventRepository = stageEventRepository;
        this.sccGroupRepository = sccGroupRepository;
        this.sourceFileRepository = sourceFileRepository;
        this.dependencyRepository = dependencyRepository;
        this.issueRepository = issueRepository;
    }

    @Transactional
    public AnalysisEntity createQueuedAnalysis(ProjectEntity project, String archiveFilename, long archiveSizeBytes) {
        int nextSnapshot = analysisRepository.findMaxSnapshotNumberByProjectId(project.getId()) + 1;
        AnalysisEntity analysis = new AnalysisEntity(
                UUID.randomUUID(),
                project,
                nextSnapshot,
                archiveFilename,
                archiveSizeBytes
        );
        AnalysisEntity saved = analysisRepository.save(analysis);

        List<AnalysisStageEventEntity> events = new ArrayList<>(PipelineStage.values().length);
        for (PipelineStage stage : PipelineStage.values()) {
            events.add(new AnalysisStageEventEntity(UUID.randomUUID(), saved, stage, StageStatus.QUEUED));
        }
        stageEventRepository.saveAll(events);
        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markStageActive(UUID analysisId, PipelineStage stage, String detail) {
        AnalysisEntity analysis = analysisRepository.findById(analysisId).orElseThrow();
        Instant now = Instant.now();
        if (analysis.getStatus() == AnalysisStatus.QUEUED) {
            analysis.setStatus(AnalysisStatus.RUNNING);
            analysis.setStartedAt(now);
        }
        analysis.setCurrentStage(stage);
        analysisRepository.save(analysis);

        stageEventRepository.findByAnalysisIdAndStage(analysisId, stage).ifPresent(event -> {
            event.setStatus(StageStatus.ACTIVE);
            event.setStartedAt(now);
            event.setDetail(truncate(detail, 255));
            stageEventRepository.save(event);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markStageCompleted(UUID analysisId, PipelineStage stage, StageStatus status, long durationMs, String detail) {
        stageEventRepository.findByAnalysisIdAndStage(analysisId, stage).ifPresent(event -> {
            event.setStatus(status);
            event.setDurationMs(durationMs);
            event.setDetail(truncate(detail, 255));
            event.setCompletedAt(Instant.now());
            stageEventRepository.save(event);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void updateProgressCounts(UUID analysisId, int processedFiles, int totalFiles) {
        analysisRepository.findById(analysisId).ifPresent(analysis -> {
            analysis.setProcessedFiles(processedFiles);
            analysis.setTotalFiles(totalFiles);
            analysisRepository.save(analysis);
        });
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markFailed(UUID analysisId, PipelineStage failedStage, String errorMessage, long durationMs) {
        Instant now = Instant.now();
        analysisRepository.findById(analysisId).ifPresent(analysis -> {
            analysis.setStatus(AnalysisStatus.FAILED);
            analysis.setCurrentStage(failedStage);
            analysis.setErrorMessage(errorMessage);
            analysis.setDurationMs(durationMs);
            analysis.setCompletedAt(now);
            analysisRepository.save(analysis);
        });

        stageEventRepository.findByAnalysisIdAndStage(analysisId, failedStage).ifPresent(event -> {
            event.setStatus(StageStatus.FAILED);
            event.setDetail(truncate(errorMessage, 255));
            event.setCompletedAt(now);
            stageEventRepository.save(event);
        });
    }

    @Transactional
    public void saveCompletedSnapshot(
            UUID analysisId,
            GraphAssemblyResult assembly,
            SccResult sccResult,
            long durationMs
    ) {
        AnalysisEntity analysis = analysisRepository.findById(analysisId).orElseThrow();
        DependencyGraph graph = assembly.graph();

        // 1. Persist SCC groups and map SCC index -> entity
        Map<Integer, SccGroupEntity> sccEntitiesByIndex = new HashMap<>();
        List<SccGroupEntity> sccEntities = new ArrayList<>(sccResult.components().size());
        for (StronglyConnectedComponent component : sccResult.components()) {
            List<String> cyclePaths = component.representativeCycle().stream()
                    .map(nodeId -> graph.getNode(nodeId).map(FileNode::relativePath).orElse(nodeId))
                    .toList();
            SccGroupEntity entity = new SccGroupEntity(
                    UUID.randomUUID(),
                    analysis,
                    component.id(),
                    component.cyclic(),
                    component.selfLoop(),
                    component.size(),
                    cyclePaths
            );
            sccEntities.add(entity);
            sccEntitiesByIndex.put(component.id(), entity);
        }
        sccGroupRepository.saveAll(sccEntities);

        // 2. Count unresolved dependencies per source file for fast table rendering
        Map<String, Integer> unresolvedBySourcePath = new HashMap<>();
        for (ResolvedDependency dep : assembly.allDependencies()) {
            if (dep.status() == com.codeatlas.core.graph.ResolutionStatus.UNRESOLVED
                    || dep.status() == com.codeatlas.core.graph.ResolutionStatus.UNSUPPORTED_DYNAMIC) {
                unresolvedBySourcePath.merge(dep.sourcePath(), 1, Integer::sum);
            }
        }

        // 3. Persist source files
        Map<String, SourceFileEntity> fileEntitiesByPath = new HashMap<>();
        List<SourceFileEntity> sourceFileEntities = new ArrayList<>(assembly.files().size());
        int parsedFiles = 0;
        int warningFiles = 0;
        int failedFiles = 0;

        for (ParsedFileResult parsed : assembly.files()) {
            FileNode node = graph.findByPath(parsed.relativePath()).orElseThrow();
            Integer sccIndex = sccResult.nodeToSccId().get(node.id());
            SccGroupEntity sccGroup = sccIndex == null ? null : sccEntitiesByIndex.get(sccIndex);
            boolean inCycle = sccGroup != null && sccGroup.isCyclic();

            if (parsed.parseStatus() == ParseStatus.PARSED) {
                parsedFiles++;
            } else if (parsed.parseStatus() == ParseStatus.PARSED_WITH_WARNINGS) {
                warningFiles++;
            } else {
                failedFiles++;
            }

            SourceFileEntity entity = new SourceFileEntity(
                    UUID.randomUUID(),
                    analysis,
                    sccGroup,
                    node.relativePath(),
                    node.folder(),
                    node.fileName(),
                    node.language(),
                    node.extension(),
                    parsed.sizeBytes(),
                    parsed.lineCount(),
                    parsed.contentHash(),
                    parsed.parseStatus(),
                    inCycle,
                    graph.getOutDegree(node.id()),
                    graph.getInDegree(node.id()),
                    unresolvedBySourcePath.getOrDefault(node.relativePath(), 0),
                    parsed.exports()
            );
            sourceFileEntities.add(entity);
            fileEntitiesByPath.put(node.relativePath(), entity);
        }
        sourceFileRepository.saveAll(sourceFileEntities);

        // 4. Persist all dependency statements (resolved, external, unresolved, dynamic)
        List<DependencyEntity> dependencyEntities = new ArrayList<>(assembly.allDependencies().size());
        for (ResolvedDependency dep : assembly.allDependencies()) {
            SourceFileEntity source = fileEntitiesByPath.get(dep.sourcePath());
            SourceFileEntity target = dep.targetPath() == null ? null : fileEntitiesByPath.get(dep.targetPath());
            boolean cycleEdge = dep.isResolved() && sccResult.isCycleEdge(new EdgeKey(dep.sourceFileId(), dep.targetFileId()));

            dependencyEntities.add(new DependencyEntity(
                    UUID.randomUUID(),
                    analysis,
                    source,
                    target,
                    dep.originalSpecifier(),
                    dep.kind(),
                    dep.status(),
                    dep.typeOnly(),
                    dep.sourceLine(),
                    dep.sourceColumn(),
                    cycleEdge
            ));
        }
        dependencyRepository.saveAll(dependencyEntities);

        // 5. Persist issues
        List<AnalysisIssueEntity> issueEntities = new ArrayList<>(assembly.allIssues().size());
        for (ParsedIssue issue : assembly.allIssues()) {
            IssueSeverity severity = parseSeverity(issue.severity());
            issueEntities.add(new AnalysisIssueEntity(
                    UUID.randomUUID(),
                    analysis,
                    issue.type(),
                    severity,
                    issue.filePath(),
                    issue.line(),
                    issue.column(),
                    issue.message(),
                    Map.of()
            ));
        }
        issueRepository.saveAll(issueEntities);

        // 6. Finalize analysis summary
        boolean hasWarnings = warningFiles > 0 || failedFiles > 0 || !assembly.allIssues().isEmpty();
        analysis.setStatus(hasWarnings ? AnalysisStatus.COMPLETED_WITH_WARNINGS : AnalysisStatus.COMPLETED);
        analysis.setCurrentStage(PipelineStage.REPORT_GENERATION);
        analysis.setTotalFiles(assembly.files().size());
        analysis.setProcessedFiles(assembly.files().size());
        analysis.setParsedFiles(parsedFiles);
        analysis.setWarningFiles(warningFiles);
        analysis.setFailedFiles(failedFiles);
        analysis.setTotalDependencies(assembly.allDependencies().size());
        analysis.setResolvedDependencies(assembly.resolvedCount());
        analysis.setExternalDependencies(assembly.externalCount());
        analysis.setUnresolvedDependencies(assembly.unresolvedCount());
        analysis.setUnsupportedDynamicDependencies(assembly.unsupportedDynamicCount());
        analysis.setSccCount(sccResult.components().size());
        analysis.setCircularGroupCount(sccResult.cyclicComponents().size());
        analysis.setFilesInCyclesCount(sccResult.filesInCyclesCount());
        analysis.setAcyclic(!sccResult.hasCycles());
        analysis.setDurationMs(durationMs);
        analysis.setCompletedAt(Instant.now());
        analysisRepository.save(analysis);
    }

    private static IssueSeverity parseSeverity(String raw) {
        if (raw == null) {
            return IssueSeverity.WARNING;
        }
        try {
            return IssueSeverity.valueOf(raw.toUpperCase());
        } catch (IllegalArgumentException ex) {
            return IssueSeverity.WARNING;
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
