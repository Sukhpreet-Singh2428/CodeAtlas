package com.codeatlas.api.controller;

import com.codeatlas.api.dto.FileDtos;
import com.codeatlas.api.dto.PageResponse;
import com.codeatlas.api.service.AnalysisQueryService;
import com.codeatlas.core.resolver.ParseStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analyses/{analysisId}/files")
@Tag(name = "Source Files")
public class FileController {

    private final AnalysisQueryService queryService;

    public FileController(AnalysisQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping
    @Operation(summary = "List source files in a completed snapshot with filtering, sorting, and pagination")
    public ResponseEntity<PageResponse<FileDtos.SourceFileSummaryResponse>> listFiles(
            @PathVariable UUID analysisId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String folder,
            @RequestParam(required = false) ParseStatus parseStatus,
            @RequestParam(required = false) Boolean inCycle,
            @RequestParam(required = false) String extension,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return ResponseEntity.ok(queryService.listFiles(analysisId, q, folder, parseStatus, inCycle, extension, sort, page, size));
    }

    @GetMapping("/{fileId}")
    @Operation(summary = "Get source file metadata, exports, cycle status, and issues")
    public ResponseEntity<FileDtos.SourceFileDetailResponse> getFileDetail(
            @PathVariable UUID analysisId,
            @PathVariable UUID fileId
    ) {
        return ResponseEntity.ok(queryService.getFileDetail(analysisId, fileId));
    }

    @GetMapping("/{fileId}/dependencies")
    @Operation(summary = "Get outgoing imports (files this file imports)")
    public ResponseEntity<List<FileDtos.DependencyRecordResponse>> getDependencies(
            @PathVariable UUID analysisId,
            @PathVariable UUID fileId
    ) {
        return ResponseEntity.ok(queryService.getOutgoingDependencies(analysisId, fileId));
    }

    @GetMapping("/{fileId}/dependents")
    @Operation(summary = "Get incoming reverse dependencies (files that import this file)")
    public ResponseEntity<List<FileDtos.DependencyRecordResponse>> getDependents(
            @PathVariable UUID analysisId,
            @PathVariable UUID fileId
    ) {
        return ResponseEntity.ok(queryService.getIncomingDependents(analysisId, fileId));
    }
}
