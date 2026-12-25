package com.codeatlas.api.pipeline;

import com.codeatlas.api.ingestion.ArchiveSecurityProperties;
import com.codeatlas.api.ingestion.SafeZipExtractor;
import com.codeatlas.api.ingestion.SourceFileDiscovery;
import com.codeatlas.api.ingestion.TempWorkspaceManager;
import com.codeatlas.api.parser.SubprocessParserClient;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.service.SnapshotPersistenceService;
import com.codeatlas.core.algorithm.SccResult;
import com.codeatlas.core.resolver.GraphAssemblyResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.core.task.SyncTaskExecutor;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Executes the complete 8-stage pipeline end-to-end on a zipped copy of
 * sample-projects/commerce-platform-mini/ using real ZIP extraction, file discovery,
 * Babel AST subprocess parsing, Java dependency resolution, and Tarjan SCC analysis,
 * while verifying exact stage order, snapshot metrics, and temporary-file cleanup.
 */
class AnalysisPipelineServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void runsAllEightStagesAndCleansUpTemporaryWorkspace() throws IOException {
        ArchiveSecurityProperties props = new ArchiveSecurityProperties();
        props.setTempDir(tempDir.toString());

        TempWorkspaceManager workspaceManager = new TempWorkspaceManager(props);
        SafeZipExtractor extractor = new SafeZipExtractor(props);
        SourceFileDiscovery discovery = new SourceFileDiscovery(props);
        SampleProjectService sampleService = new SampleProjectService(workspaceManager);
        SubprocessParserClient parserClient = new SubprocessParserClient(
                new ObjectMapper(),
                "node",
                "../parser-service/dist/src/cli.js",
                30
        );
        SnapshotPersistenceService persistence = mock(SnapshotPersistenceService.class);

        AnalysisPipelineService pipeline = new AnalysisPipelineService(
                extractor, discovery, workspaceManager, parserClient, persistence, new SyncTaskExecutor()
        );

        UUID analysisId = UUID.randomUUID();
        Path stagedZip = sampleService.stageSampleArchive(analysisId);
        assertTrue(Files.isRegularFile(stagedZip));

        AnalysisJobRequest request = new AnalysisJobRequest(
                analysisId, stagedZip, Set.of(), List.of(), Set.of()
        );
        pipeline.execute(request);

        // Verify exact 8-stage progression order
        InOrder order = inOrder(persistence);
        for (PipelineStage stage : PipelineStage.values()) {
            order.verify(persistence).markStageActive(eq(analysisId), eq(stage), anyString());
        }

        ArgumentCaptor<GraphAssemblyResult> assemblyCaptor = ArgumentCaptor.forClass(GraphAssemblyResult.class);
        ArgumentCaptor<SccResult> sccCaptor = ArgumentCaptor.forClass(SccResult.class);
        verify(persistence).saveCompletedSnapshot(eq(analysisId), assemblyCaptor.capture(), sccCaptor.capture(), anyLong());
        verify(persistence, never()).markFailed(eq(analysisId), org.mockito.ArgumentMatchers.any(), anyString(), anyLong());

        GraphAssemblyResult assembly = assemblyCaptor.getValue();
        SccResult scc = sccCaptor.getValue();
        assertEquals(13, assembly.graph().nodeCount());
        assertEquals(1, assembly.externalCount());
        assertEquals(1, assembly.unresolvedCount());
        assertEquals(1, assembly.unsupportedDynamicCount());
        assertEquals(2, scc.cyclicComponents().size());
        assertEquals(4, scc.filesInCyclesCount());
        // Verify SHA-256 and byte sizes were merged back onto ParsedFileResult
        assertTrue(assembly.files().stream().allMatch(f -> f.sizeBytes() > 0 && f.contentHash().length() == 64));

        // Verify guaranteed temp cleanup
        assertFalse(Files.exists(stagedZip), "Staged archive must be deleted after pipeline completion");
        assertFalse(Files.exists(tempDir.resolve("run-" + analysisId)), "Extracted workspace must be deleted after pipeline completion");
    }
}
