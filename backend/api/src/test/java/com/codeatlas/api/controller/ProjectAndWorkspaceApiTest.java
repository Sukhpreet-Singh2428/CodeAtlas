package com.codeatlas.api.controller;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.dto.ProjectDtos;
import com.codeatlas.api.exception.ConflictException;
import com.codeatlas.api.exception.ResourceNotFoundException;
import com.codeatlas.api.persistence.entity.AnalysisStatus;
import com.codeatlas.api.persistence.entity.PipelineStage;
import com.codeatlas.api.service.ProjectService;
import com.codeatlas.api.service.WorkspaceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ProjectController.class, WorkspaceController.class})
class ProjectAndWorkspaceApiTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProjectService projectService;

    @MockitoBean
    private WorkspaceService workspaceService;

    @Test
    void createsListsAndDeletesProjectsWithValidationAndConflictMapping() throws Exception {
        UUID id = UUID.randomUUID();
        ProjectDtos.ProjectResponse response = new ProjectDtos.ProjectResponse(
                id, "commerce-platform", "Main repo", Instant.now(), Instant.now(), null
        );
        when(projectService.create(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"commerce-platform\",\"description\":\"Main repo\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("commerce-platform"));

        // Validation error returns 400 with fieldErrors
        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));

        // Duplicate name returns 409
        when(projectService.create(any())).thenThrow(new ConflictException("DUPLICATE_PROJECT_NAME", "Already exists"));
        mockMvc.perform(post("/api/v1/projects")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"commerce-platform\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("DUPLICATE_PROJECT_NAME"));

        // Missing project returns 404
        UUID missingId = UUID.randomUUID();
        when(projectService.getById(missingId)).thenThrow(new ResourceNotFoundException("Project not found"));
        mockMvc.perform(get("/api/v1/projects/{id}", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // List returns pagination envelope
        when(projectService.list(null, 0, 20)).thenReturn(new PageResponse<>(List.of(response), 0, 20, 1, 1));
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        // Delete returns 204
        doNothing().when(projectService).delete(id);
        mockMvc.perform(delete("/api/v1/projects/{id}", id))
                .andExpect(status().isNoContent());
    }

    @Test
    void triggersSampleProjectAnalysisAndReturns202() throws Exception {
        UUID projectId = UUID.randomUUID();
        UUID analysisId = UUID.randomUUID();
        AnalysisDtos.AnalysisDetailResponse detail = new AnalysisDtos.AnalysisDetailResponse(
                analysisId, projectId, "commerce-platform-mini", 1, AnalysisStatus.QUEUED,
                PipelineStage.ARCHIVE_VALIDATION, "commerce-platform-mini.zip", 1024L,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null, null, null, List.of(), null, null, Instant.now()
        );
        when(projectService.createAndAnalyzeSampleProject()).thenReturn(detail);

        mockMvc.perform(post("/api/v1/projects/sample"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.projectName").value("commerce-platform-mini"));
    }

    @Test
    void readsAndUpdatesWorkspaceSettingsAndOverview() throws Exception {
        AnalysisDtos.WorkspaceSettingsDto settings = new AnalysisDtos.WorkspaceSettingsDto(
                List.of("node_modules", "dist"), List.of("*.test.ts"), List.of(".ts", ".js"), 50, Instant.now()
        );
        when(workspaceService.getSettings()).thenReturn(settings);
        when(workspaceService.updateSettings(any())).thenReturn(settings);
        when(workspaceService.getOverview()).thenReturn(new AnalysisDtos.WorkspaceOverviewResponse(
                2, 50, 120, 1, 98.0, List.of(), List.of()
        ));

        mockMvc.perform(get("/api/v1/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxArchiveSizeMb").value(50));

        mockMvc.perform(put("/api/v1/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ignoredDirectories\":[\"node_modules\"],\"ignoredFilePatterns\":[\"*.test.ts\"],\"supportedExtensions\":[\".ts\"],\"maxArchiveSizeMb\":50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxArchiveSizeMb").value(50));

        mockMvc.perform(get("/api/v1/workspace/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(2))
                .andExpect(jsonPath("$.circularDependencies").value(1));
    }
}
