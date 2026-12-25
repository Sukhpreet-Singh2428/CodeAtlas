package com.codeatlas.api.controller;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.dto.ProjectDtos;
import com.codeatlas.api.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @PostMapping
    @Operation(summary = "Create a new project")
    public ResponseEntity<ProjectDtos.ProjectResponse> create(@Valid @RequestBody ProjectDtos.CreateProjectRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(projectService.create(request));
    }

    @GetMapping
    @Operation(summary = "List projects with latest snapshot summaries")
    public ResponseEntity<PageResponse<ProjectDtos.ProjectResponse>> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(projectService.list(q, page, size));
    }

    @GetMapping("/{projectId}")
    @Operation(summary = "Get project details by ID")
    public ResponseEntity<ProjectDtos.ProjectResponse> getById(@PathVariable UUID projectId) {
        return ResponseEntity.ok(projectService.getById(projectId));
    }

    @DeleteMapping("/{projectId}")
    @Operation(summary = "Delete a project and cascade all analysis snapshots")
    public ResponseEntity<Void> delete(@PathVariable UUID projectId) {
        projectService.delete(projectId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sample")
    @Operation(summary = "Analyze the bundled commerce-platform-mini sample project through the real pipeline")
    public ResponseEntity<AnalysisDtos.AnalysisDetailResponse> analyzeSample() {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(projectService.createAndAnalyzeSampleProject());
    }
}
