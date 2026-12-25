package com.codeatlas.api.controller;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.service.WorkspaceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Workspace & Settings")
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    public WorkspaceController(WorkspaceService workspaceService) {
        this.workspaceService = workspaceService;
    }

    @GetMapping("/workspace/overview")
    @Operation(summary = "Get aggregated dashboard metrics and recent activity")
    public ResponseEntity<AnalysisDtos.WorkspaceOverviewResponse> getOverview() {
        return ResponseEntity.ok(workspaceService.getOverview());
    }

    @GetMapping("/settings")
    @Operation(summary = "Get workspace analysis exclusion rules and supported extensions")
    public ResponseEntity<AnalysisDtos.WorkspaceSettingsDto> getSettings() {
        return ResponseEntity.ok(workspaceService.getSettings());
    }

    @PutMapping("/settings")
    @Operation(summary = "Update workspace analysis exclusion rules and supported extensions")
    public ResponseEntity<AnalysisDtos.WorkspaceSettingsDto> updateSettings(
            @Valid @RequestBody AnalysisDtos.UpdateWorkspaceSettingsRequest request
    ) {
        return ResponseEntity.ok(workspaceService.updateSettings(request));
    }
}
