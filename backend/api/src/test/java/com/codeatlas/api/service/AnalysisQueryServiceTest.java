package com.codeatlas.api.service;

import com.codeatlas.api.dto.GraphDtos;
import com.codeatlas.api.persistence.entity.AnalysisEntity;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.DependencyEntity;
import com.codeatlas.api.persistence.entity.ProjectEntity;
import com.codeatlas.api.persistence.entity.SccGroupEntity;
import com.codeatlas.api.persistence.entity.SourceFileEntity;
import com.codeatlas.api.persistence.repository.AnalysisIssueRepository;
import com.codeatlas.api.persistence.repository.DependencyRepository;
import com.codeatlas.api.persistence.repository.SccGroupRepository;
import com.codeatlas.api.persistence.repository.SourceFileRepository;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;
import com.codeatlas.core.resolver.ParseStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AnalysisQueryServiceTest {

    @Test
    void reconstructsGraphForAggregatedEdgesFocusSubgraphImpactAndTopologicalOrder() {
        UUID analysisId = UUID.randomUUID();
        ProjectEntity project = new ProjectEntity(UUID.randomUUID(), "demo", null);
        AnalysisEntity analysis = new AnalysisEntity(analysisId, project, 1, "demo.zip", 100L);
        analysis.setStatus(AnalysisStatus.COMPLETED);

        SccGroupEntity cycleGroup = new SccGroupEntity(UUID.randomUUID(), analysis, 1, true, false, 2,
                List.of("src/a.ts", "src/b.ts", "src/a.ts"));

        UUID idApp = UUID.randomUUID();
        UUID idA = UUID.randomUUID();
        UUID idB = UUID.randomUUID();
        UUID idUtil = UUID.randomUUID();

        SourceFileEntity app = new SourceFileEntity(idApp, analysis, null, "src/app.ts", "src", "app.ts",
                "TypeScript", ".ts", 100, 10, "h1", ParseStatus.PARSED, false, 1, 0, 0, List.of());
        SourceFileEntity a = new SourceFileEntity(idA, analysis, cycleGroup, "src/a.ts", "src", "a.ts",
                "TypeScript", ".ts", 100, 10, "h2", ParseStatus.PARSED, true, 2, 2, 0, List.of());
        SourceFileEntity b = new SourceFileEntity(idB, analysis, cycleGroup, "src/b.ts", "src", "b.ts",
                "TypeScript", ".ts", 100, 10, "h3", ParseStatus.PARSED, true, 1, 1, 0, List.of());
        SourceFileEntity util = new SourceFileEntity(idUtil, analysis, null, "src/util.ts", "src", "util.ts",
                "TypeScript", ".ts", 100, 10, "h4", ParseStatus.PARSED, false, 0, 1, 0, List.of());

        List<SourceFileEntity> files = List.of(app, a, b, util);
        // Parallel imports from a -> util should aggregate into ONE graph edge with statementCount = 2.
        List<DependencyEntity> deps = List.of(
                new DependencyEntity(UUID.randomUUID(), analysis, app, a, "./a", DependencyKind.ES_NAMED, ResolutionStatus.RESOLVED, false, 1, 0, false),
                new DependencyEntity(UUID.randomUUID(), analysis, a, b, "./b", DependencyKind.ES_NAMED, ResolutionStatus.RESOLVED, false, 1, 0, true),
                new DependencyEntity(UUID.randomUUID(), analysis, b, a, "./a", DependencyKind.ES_NAMED, ResolutionStatus.RESOLVED, false, 1, 0, true),
                new DependencyEntity(UUID.randomUUID(), analysis, a, util, "./util", DependencyKind.ES_NAMED, ResolutionStatus.RESOLVED, false, 2, 0, false),
                new DependencyEntity(UUID.randomUUID(), analysis, a, util, "./util", DependencyKind.ES_TYPE_ONLY, ResolutionStatus.RESOLVED, true, 3, 0, false)
        );

        AnalysisService analysisService = mock(AnalysisService.class);
        SourceFileRepository fileRepo = mock(SourceFileRepository.class);
        DependencyRepository depRepo = mock(DependencyRepository.class);
        SccGroupRepository sccRepo = mock(SccGroupRepository.class);
        AnalysisIssueRepository issueRepo = mock(AnalysisIssueRepository.class);

        when(analysisService.requireCompletedAnalysis(analysisId)).thenReturn(analysis);
        when(fileRepo.findByAnalysisIdOrderByRelativePathAsc(analysisId)).thenReturn(files);
        when(depRepo.findByAnalysisIdAndResolutionStatus(analysisId, ResolutionStatus.RESOLVED)).thenReturn(deps);

        AnalysisQueryService service = new AnalysisQueryService(analysisService, fileRepo, depRepo, sccRepo, issueRepo);

        // 1. Aggregated graph edges
        GraphDtos.DependencyGraphResponse fullGraph = service.getGraph(analysisId, "ALL", null, null, null, 500);
        assertEquals(4, fullGraph.nodes().size());
        assertEquals(4, fullGraph.edges().size());
        GraphDtos.GraphEdgeDto aToUtil = fullGraph.edges().stream()
                .filter(e -> e.source().equals(idA) && e.target().equals(idUtil))
                .findFirst().orElseThrow();
        assertEquals(2, aToUtil.statementCount());

        // 2. Cycles-only filter
        GraphDtos.DependencyGraphResponse cyclesOnly = service.getGraph(analysisId, "CYCLES_ONLY", null, null, null, 500);
        assertEquals(2, cyclesOnly.nodes().size());
        assertEquals(2, cyclesOnly.edges().size());

        // 3. Focus neighborhood (depth 1 around util includes util and a)
        GraphDtos.DependencyGraphResponse focus = service.getGraph(analysisId, "ALL", null, idUtil, 1, 500);
        assertEquals(2, focus.nodes().size());

        // 4. Reverse-graph BFS impact analysis on util
        GraphDtos.ImpactAnalysisResponse impact = service.analyzeImpact(analysisId, new GraphDtos.ImpactRequest(idUtil, null, null));
        assertEquals(1, impact.directDependentCount());
        assertEquals(2, impact.transitiveDependentCount());
        assertEquals(3, impact.totalAffectedCount());
        assertTrue(impact.transitiveDependents().stream()
                .anyMatch(f -> f.relativePath().equals("src/app.ts")
                        && f.shortestPath().equals(List.of("src/app.ts", "src/a.ts", "src/util.ts"))));

        // 5. Topological sort unavailable due to cycle {a, b}
        GraphDtos.TopologicalOrderResponse topo = service.getTopologicalOrder(analysisId);
        assertFalse(topo.available());
        assertTrue(topo.blockedFilePaths().contains("src/a.ts"));
        assertTrue(topo.blockedFilePaths().contains("src/b.ts"));
    }
}
