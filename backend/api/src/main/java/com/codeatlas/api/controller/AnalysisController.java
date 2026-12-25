package com.codeatlas.api.controller;

import com.codeatlas.api.dto.AnalysisDtos;
import com.codeatlas.api.dto.FileDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.service.AnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Analyses")
public class AnalysisController {

    private final AnalysisService analysisService;

    public AnalysisController(AnalysisService analysisService) {
        this.analysisService = analysisService;
    }

    @PostMapping(value = "/projects/{projectId}/analyses", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a project ZIP archive and start an asynchronous analysis snapshot")
    public ResponseEntity<AnalysisDtos.AnalysisDetailResponse> uploadAndAnalyze(
            @PathVariable UUID projectId,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String ignoredDirs,
            @RequestParam(required = false) String ignoredPatterns
    ) {
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(analysisService.uploadAndEnqueue(projectId, file, ignoredDirs, ignoredPatterns));
    }

    @GetMapping("/projects/{projectId}/analyses")
    @Operation(summary = "List immutable analysis snapshots for a project")
    public ResponseEntity<PageResponse<AnalysisDtos.AnalysisDetailResponse>> listByProject(
            @PathVariable UUID projectId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(analysisService.listByProject(projectId, page, size));
    }

    @GetMapping("/analyses/{analysisId}")
    @Operation(summary = "Get analysis job status and progress across all 8 pipeline stages")
    public ResponseEntity<AnalysisDtos.AnalysisDetailResponse> getDetail(@PathVariable UUID analysisId) {
        return ResponseEntity.ok(analysisService.getDetail(analysisId));
    }

    @GetMapping("/analyses/{analysisId}/summary")
    @Operation(summary = "Get aggregated snapshot metrics and summary")
    public ResponseEntity<AnalysisDtos.AnalysisSummaryResponse> getSummary(@PathVariable UUID analysisId) {
        return ResponseEntity.ok(analysisService.getSummary(analysisId));
    }

    @GetMapping("/analyses/{analysisId}/issues")
    @Operation(summary = "List parse warnings, unresolved imports, and errors for an analysis")
    public ResponseEntity<List<FileDtos.IssueResponse>> getIssues(@PathVariable UUID analysisId) {
        return ResponseEntity.ok(analysisService.getIssues(analysisId));
    }
}
