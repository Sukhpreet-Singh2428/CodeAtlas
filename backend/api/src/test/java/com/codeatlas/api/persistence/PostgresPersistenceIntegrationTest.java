package com.codeatlas.api.persistence;

import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.entity.WorkspaceSettingsEntity;
import com.codeatlas.api.persistence.repository.AnalysisRepository;
import com.codeatlas.api.persistence.repository.AnalysisStageEventRepository;
import com.codeatlas.api.persistence.repository.DependencyRepository;
import com.codeatlas.api.persistence.repository.ProjectRepository;
import com.codeatlas.api.persistence.repository.SccGroupRepository;
import com.codeatlas.api.persistence.repository.SourceFileRepository;
import com.codeatlas.api.persistence.repository.WorkspaceSettingsRepository;
import com.codeatlas.api.persistence.service.SnapshotPersistenceService;
import com.codeatlas.core.algorithm.SccResult;
import com.codeatlas.core.algorithm.TarjanSccFinder;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.resolver.GraphAssemblyResult;
import com.codeatlas.core.resolver.GraphBuilder;
import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedExport;
import com.codeatlas.core.resolver.ParsedFileResult;
import com.codeatlas.core.resolver.ParsedImport;
import com.codeatlas.core.resolver.TsConfigPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live PostgreSQL 18 integration test covering Flyway V1 migration, Hibernate ddl-auto=validate,
 * atomic snapshot persistence, case-insensitive unique project names, and cascade deletion.
 *
 * <p>Activated automatically when {@code DB_PASSWORD} is supplied in the environment.</p>
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_PASSWORD", matches = ".+")
class PostgresPersistenceIntegrationTest {

    @Autowired private ProjectRepository projectRepository;
    @Autowired private AnalysisRepository analysisRepository;
    @Autowired private AnalysisStageEventRepository stageEventRepository;
    @Autowired private SccGroupRepository sccGroupRepository;
    @Autowired private SourceFileRepository sourceFileRepository;
    @Autowired private DependencyRepository dependencyRepository;
    @Autowired private WorkspaceSettingsRepository settingsRepository;
    @Autowired private SnapshotPersistenceService snapshotPersistenceService;

    @Test
    void persistsSnapshotEnforcesConstraintsAndCascadesDelete() {
        WorkspaceSettingsEntity settings = settingsRepository.findById(WorkspaceSettingsEntity.SINGLETON_ID).orElseThrow();
        assertEquals(50, settings.getMaxArchiveSizeMb());

        String uniqueName = "it-codeatlas-" + UUID.randomUUID().toString().substring(0, 8);
        ProjectEntity project = projectRepository.saveAndFlush(new ProjectEntity(UUID.randomUUID(), uniqueName, "Integration test"));
        try {
            // Case-insensitive unique constraint check
            assertThrows(DataIntegrityViolationException.class, () ->
                    projectRepository.saveAndFlush(new ProjectEntity(UUID.randomUUID(), uniqueName.toUpperCase(), "dup")));

            AnalysisEntity analysis = snapshotPersistenceService.createQueuedAnalysis(project, "mini.zip", 1024L);
            assertEquals(1, analysis.getSnapshotNumber());
            assertEquals(8, stageEventRepository.findByAnalysisId(analysis.getId()).size());

            ParsedFileResult a = new ParsedFileResult(
                    "src/a.ts", ParseStatus.PARSED, 10, 120L, "hash-a",
                    List.of(new ParsedExport("run", "NAMED", 1, 0)),
                    List.of(
                            new ParsedImport("./b", DependencyKind.ES_NAMED, false, false, true, 1, 0),
                            new ParsedImport("./b", DependencyKind.ES_TYPE_ONLY, true, false, true, 2, 0),
                            new ParsedImport("express", DependencyKind.ES_DEFAULT, false, false, true, 3, 0)
                    ),
                    List.of()
            );
            ParsedFileResult b = new ParsedFileResult(
                    "src/b.ts", ParseStatus.PARSED, 5, 60L, "hash-b",
                    List.of(),
                    List.of(new ParsedImport("./a", DependencyKind.ES_NAMED, false, false, true, 1, 0)),
                    List.of()
            );
            GraphAssemblyResult assembly = GraphBuilder.build(List.of(a, b), TsConfigPaths.empty());
            SccResult scc = TarjanSccFinder.findStronglyConnectedComponents(assembly.graph());

            snapshotPersistenceService.saveCompletedSnapshot(analysis.getId(), assembly, scc, 150L);

            AnalysisEntity reloaded = analysisRepository.findById(analysis.getId()).orElseThrow();
            assertEquals(AnalysisStatus.COMPLETED, reloaded.getStatus());
            assertEquals(PipelineStage.REPORT_GENERATION, reloaded.getCurrentStage());
            assertFalse(reloaded.getAcyclic());
            assertEquals(1, reloaded.getCircularGroupCount());
            assertEquals(2, reloaded.getFilesInCyclesCount());
            assertEquals(2, sourceFileRepository.countByAnalysisId(analysis.getId()));
            assertEquals(4, dependencyRepository.findByAnalysisId(analysis.getId()).size());
            assertEquals(1, sccGroupRepository.findByAnalysisIdAndCyclicTrueOrderByMemberCountDescSccIndexAsc(analysis.getId()).size());
        } finally {
            projectRepository.deleteById(project.getId());
        }

        assertTrue(projectRepository.findById(project.getId()).isEmpty());
    }
}
