package com.codeatlas.api.pipeline;

import com.codeatlas.api.ingestion.DiscoveredSourceFile;
import com.codeatlas.api.ingestion.SafeZipExtractor;
import com.codeatlas.api.ingestion.SourceFileDiscovery;
import com.codeatlas.api.ingestion.TempWorkspaceManager;
import com.codeatlas.api.parser.ParserClient;
import com.codeatlas.api.parser.ParserFileInput;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.entity.StageStatus;
import com.codeatlas.api.persistence.service.SnapshotPersistenceService;
import com.codeatlas.core.algorithm.SccResult;
import com.codeatlas.core.algorithm.TarjanSccFinder;
import com.codeatlas.core.resolver.GraphAssemblyResult;
import com.codeatlas.core.resolver.GraphBuilder;
import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedFileResult;
import com.codeatlas.core.resolver.TsConfigPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates the 8-stage static analysis pipeline from staged ZIP archive through
 * AST parsing, Java dependency resolution, graph construction, Tarjan SCC analysis,
 * atomic snapshot persistence, and guaranteed temporary-file cleanup.
 */
@Service
public class AnalysisPipelineService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisPipelineService.class);

    private final SafeZipExtractor zipExtractor;
    private final SourceFileDiscovery fileDiscovery;
    private final TempWorkspaceManager workspaceManager;
    private final ParserClient parserClient;
    private final SnapshotPersistenceService persistenceService;
    private final TaskExecutor analysisExecutor;

    public AnalysisPipelineService(
            SafeZipExtractor zipExtractor,
            SourceFileDiscovery fileDiscovery,
            TempWorkspaceManager workspaceManager,
            ParserClient parserClient,
            SnapshotPersistenceService persistenceService,
            @Qualifier(AsyncConfig.ANALYSIS_EXECUTOR_BEAN) TaskExecutor analysisExecutor
    ) {
        this.zipExtractor = zipExtractor;
        this.fileDiscovery = fileDiscovery;
        this.workspaceManager = workspaceManager;
        this.parserClient = parserClient;
        this.persistenceService = persistenceService;
        this.analysisExecutor = analysisExecutor;
    }

    /**
     * Submits the job to the bounded executor after the enclosing database transaction commits,
     * preventing worker threads from racing ahead of the queued {@code analyses} row.
     */
    public void enqueueAfterCommit(AnalysisJobRequest request) {
        Runnable task = () -> execute(request);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    analysisExecutor.execute(task);
                }
            });
        } else {
            analysisExecutor.execute(task);
        }
    }

    public void execute(AnalysisJobRequest request) {
        UUID analysisId = request.analysisId();
        long pipelineStart = System.nanoTime();
        PipelineStage activeStage = PipelineStage.ARCHIVE_VALIDATION;
        Path workspace = null;

        try {
            // 1. Archive validation & safe extraction
            activeStage = PipelineStage.ARCHIVE_VALIDATION;
            long stageStart = startStage(analysisId, activeStage, "Validating archive format and limits");
            workspace = workspaceManager.createWorkspace(analysisId);
            SafeZipExtractor.ExtractionSummary extraction = zipExtractor.validateAndExtract(request.archivePath(), workspace);
            completeStage(analysisId, activeStage, StageStatus.DONE, stageStart,
                    extraction.extractedFiles() + " files extracted safely");

            // 2. Source-file discovery
            activeStage = PipelineStage.SOURCE_DISCOVERY;
            stageStart = startStage(analysisId, activeStage, "Scanning supported JS/TS source files");
            SourceFileDiscovery.DiscoveryResult discovery = fileDiscovery.discover(
                    workspace,
                    request.ignoredDirectories(),
                    request.ignoredFilePatterns(),
                    request.supportedExtensions()
            );
            int totalFiles = discovery.sourceFiles().size();
            persistenceService.updateProgressCounts(analysisId, 0, totalFiles);
            completeStage(analysisId, activeStage, StageStatus.DONE, stageStart, totalFiles + " source files found");

            // 3. AST parsing via isolated Babel subprocess
            activeStage = PipelineStage.AST_PARSING;
            stageStart = startStage(analysisId, activeStage, "Parsing " + totalFiles + " files with @babel/parser");
            List<ParserFileInput> parserInputs = discovery.sourceFiles().stream()
                    .map(f -> new ParserFileInput(f.relativePath(), f.absolutePath(), f.extension()))
                    .toList();
            List<ParsedFileResult> rawParsed = parserClient.parseFiles(parserInputs);
            long parseWarnings = rawParsed.stream().filter(f -> f.parseStatus() != ParseStatus.PARSED).count();
            completeStage(
                    analysisId,
                    activeStage,
                    parseWarnings > 0 ? StageStatus.WARNING : StageStatus.DONE,
                    stageStart,
                    parseWarnings > 0 ? totalFiles + " parsed (" + parseWarnings + " with warnings/errors)" : totalFiles + " parsed cleanly"
            );

            // 4. Dependency extraction & metadata enrichment (SHA-256 + byte size)
            activeStage = PipelineStage.DEPENDENCY_EXTRACTION;
            stageStart = startStage(analysisId, activeStage, "Normalizing AST import/export declarations");
            List<ParsedFileResult> enrichedFiles = mergeDiscoveryMetadata(discovery.sourceFiles(), rawParsed);
            int totalStatements = enrichedFiles.stream().mapToInt(f -> f.imports().size()).sum();
            persistenceService.updateProgressCounts(analysisId, totalFiles, totalFiles);
            completeStage(analysisId, activeStage, StageStatus.DONE, stageStart, totalStatements + " import statements extracted");

            // 5 & 6. Import resolution & graph construction (Java GraphBuilder)
            activeStage = PipelineStage.IMPORT_RESOLUTION;
            stageStart = startStage(analysisId, activeStage, "Resolving relative, index, and tsconfig alias imports");
            TsConfigPaths tsConfig = loadTsConfig(discovery);
            GraphAssemblyResult assembly = GraphBuilder.build(enrichedFiles, tsConfig, path -> path);
            completeStage(
                    analysisId,
                    activeStage,
                    assembly.unresolvedCount() > 0 || assembly.unsupportedDynamicCount() > 0
                            ? StageStatus.WARNING : StageStatus.DONE,
                    stageStart,
                    assembly.resolvedCount() + " resolved, " + assembly.externalCount() + " external, "
                            + assembly.unresolvedCount() + " unresolved"
            );

            activeStage = PipelineStage.GRAPH_CONSTRUCTION;
            stageStart = startStage(analysisId, activeStage, "Building forward and reverse adjacency lists");
            int nodeCount = assembly.graph().nodeCount();
            int uniqueEdgeCount = assembly.graph().edgeCount();
            completeStage(analysisId, activeStage, StageStatus.DONE, stageStart,
                    nodeCount + " nodes, " + uniqueEdgeCount + " unique directed edges");

            // 7. Graph analysis (Tarjan SCC & cycle edges)
            activeStage = PipelineStage.GRAPH_ANALYSIS;
            stageStart = startStage(analysisId, activeStage, "Running iterative Tarjan SCC & cycle analysis");
            SccResult sccResult = TarjanSccFinder.findStronglyConnectedComponents(assembly.graph());
            int cyclicGroups = sccResult.cyclicComponents().size();
            completeStage(
                    analysisId,
                    activeStage,
                    cyclicGroups > 0 ? StageStatus.WARNING : StageStatus.DONE,
                    stageStart,
                    cyclicGroups == 0 ? "Acyclic graph (0 circular groups)"
                            : cyclicGroups + " circular group(s), " + sccResult.filesInCyclesCount() + " files"
            );

            // 8. Report generation & atomic snapshot persistence
            activeStage = PipelineStage.REPORT_GENERATION;
            stageStart = startStage(analysisId, activeStage, "Persisting immutable analysis snapshot");
            long totalDurationMs = elapsedMs(pipelineStart);
            persistenceService.saveCompletedSnapshot(analysisId, assembly, sccResult, totalDurationMs);
            completeStage(analysisId, activeStage, StageStatus.DONE, stageStart, "Snapshot persisted");

            log.info("Analysis {} completed in {} ms ({} files, {} unique edges, {} cyclic SCCs).",
                    analysisId, totalDurationMs, nodeCount, uniqueEdgeCount, cyclicGroups);
        } catch (Exception ex) {
            long totalDurationMs = elapsedMs(pipelineStart);
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            log.error("Analysis {} failed at stage {}: {}", analysisId, activeStage, message, ex);
            persistenceService.markFailed(analysisId, activeStage, message, totalDurationMs);
        } finally {
            workspaceManager.deleteQuietly(workspace);
            workspaceManager.deleteQuietly(request.archivePath());
        }
    }

    private long startStage(UUID analysisId, PipelineStage stage, String detail) {
        persistenceService.markStageActive(analysisId, stage, detail);
        return System.nanoTime();
    }

    private void completeStage(UUID analysisId, PipelineStage stage, StageStatus status, long startNano, String detail) {
        persistenceService.markStageCompleted(analysisId, stage, status, elapsedMs(startNano), detail);
    }

    private static long elapsedMs(long startNano) {
        return Math.max(0L, (System.nanoTime() - startNano) / 1_000_000L);
    }

    private static List<ParsedFileResult> mergeDiscoveryMetadata(
            List<DiscoveredSourceFile> discovered,
            List<ParsedFileResult> rawParsed
    ) {
        Map<String, DiscoveredSourceFile> metaByPath = new HashMap<>(discovered.size());
        for (DiscoveredSourceFile file : discovered) {
            metaByPath.put(file.relativePath(), file);
        }
        List<ParsedFileResult> enriched = new ArrayList<>(rawParsed.size());
        for (ParsedFileResult parsed : rawParsed) {
            DiscoveredSourceFile meta = metaByPath.get(parsed.relativePath());
            long sizeBytes = meta == null ? parsed.sizeBytes() : meta.sizeBytes();
            String hash = meta == null ? parsed.contentHash() : meta.contentHash();
            enriched.add(new ParsedFileResult(
                    parsed.relativePath(),
                    parsed.parseStatus(),
                    parsed.lineCount(),
                    sizeBytes,
                    hash,
                    parsed.exports(),
                    parsed.imports(),
                    parsed.issues()
            ));
        }
        return enriched;
    }

    private static TsConfigPaths loadTsConfig(SourceFileDiscovery.DiscoveryResult discovery) {
        if (discovery.tsConfigPath().isEmpty()) {
            return TsConfigPaths.empty();
        }
        try {
            String raw = Files.readString(discovery.tsConfigPath().get());
            return TsConfigPaths.parseJsonc(raw);
        } catch (IOException ex) {
            log.warn("Unable to read tsconfig.json at {}: {}", discovery.tsConfigPath().get(), ex.getMessage());
            return TsConfigPaths.empty();
        }
    }
}
