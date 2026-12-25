package com.codeatlas.api.controller;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.GraphDtos;
import com.codeatlas.api.exception.ConflictException;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.service.AnalysisQueryService;
import com.codeatlas.api.service.AnalysisService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AnalysisController.class, GraphController.class, FileController.class})
class GraphAndAnalysisApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AnalysisService analysisService;

    @MockitoBean
    private AnalysisQueryService queryService;

    @Test
    void uploadsZipArchiveAndReturns202Accepted() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID analysisId = UUID.randomUUID();
        AnalysisDtos.AnalysisDetailResponse detail = new AnalysisDtos.AnalysisDetailResponse(
                analysisId, projectId, "demo", 1, AnalysisStatus.QUEUED,
                PipelineStage.ARCHIVE_VALIDATION, "demo.zip", 128L,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, null, null, List.of(), null, null, Instant.now()
        );
        when(analysisService.uploadAndEnqueue(eq(projectId), any(), any(), any())).thenReturn(detail);

        MockMultipartFile file = new MockMultipartFile("file", "demo.zip", "application/zip", new byte[]{80, 75, 3, 4});
        mockMvc.perform(multipart("/api/v1/projects/{projectId}/analyses", projectId).file(file))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(analysisId.toString()))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void returns409WhenQueryingGraphOfRunningAnalysis() throws Exception {
        UUID analysisId = UUID.randomUUID();
        when(queryService.getGraph(eq(analysisId), any(), any(), any(), any(), eq(500)))
                .thenThrow(new ConflictException("ANALYSIS_IN_PROGRESS", "Analysis is still RUNNING."));

        mockMvc.perform(get("/api/v1/analyses/{analysisId}/graph", analysisId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ANALYSIS_IN_PROGRESS"));
    }

    @Test
    void returnsImpactCyclesAndTopologicalOrderResponses() throws Exception {
        UUID analysisId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        when(queryService.analyzeImpact(eq(analysisId), any())).thenReturn(new GraphDtos.ImpactAnalysisResponse(
                new GraphDtos.TargetFileRef(targetId, "src/utils/validator.ts"),
                13, 1, 2, 3, 23.08, 2, List.of("src/services", "src/app"), false,
                List.of(), List.of()
        ));
        when(queryService.getCycles(analysisId)).thenReturn(new GraphDtos.CyclesResponse(
                analysisId, 1, 2, false, List.of()
        ));
        when(queryService.getTopologicalOrder(analysisId)).thenReturn(new GraphDtos.TopologicalOrderResponse(
                analysisId, false, false, "DEPENDENCY_FIRST", "Cyclic graph", List.of(), 2, List.of("a.ts", "b.ts")
        ));

        mockMvc.perform(post("/api/v1/analyses/{analysisId}/impact", analysisId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"relativePath\":\"src/utils/validator.ts\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAffectedCount").value(3))
                .andExpect(jsonPath("$.targetFile.relativePath").value("src/utils/validator.ts"));

        mockMvc.perform(get("/api/v1/analyses/{analysisId}/cycles", analysisId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.circularGroupCount").value(1));

        mockMvc.perform(get("/api/v1/analyses/{analysisId}/topological-order", analysisId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.blockedFileCount").value(2));
    }
}
