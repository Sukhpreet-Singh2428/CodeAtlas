package com.codeatlas.api.controller;

import com.codeatlas.api.dto.GraphDtos;
import com.codeatlas.api.service.AnalysisQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analyses/{analysisId}")
@Tag(name = "Dependency Graph & Findings")
public class GraphController {

    private final AnalysisQueryService queryService;

    public GraphController(AnalysisQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/graph")
    @Operation(summary = "Get directed dependency graph nodes and aggregated edges for visualization (A -> B means A imports B)")
    public ResponseEntity<GraphDtos.DependencyGraphResponse> getGraph(
            @PathVariable UUID analysisId,
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(required = false) String folder,
            @RequestParam(required = false) UUID focusFileId,
            @RequestParam(required = false) Integer depth,
            @RequestParam(defaultValue = "500") int maxNodes
    ) {
        return ResponseEntity.ok(queryService.getGraph(analysisId, filter, folder, focusFileId, depth, maxNodes));
    }

    @PostMapping("/impact")
    @Operation(summary = "Run reverse-graph BFS change-impact analysis for a target file")
    public ResponseEntity<GraphDtos.ImpactAnalysisResponse> analyzeImpact(
            @PathVariable UUID analysisId,
            @Valid @RequestBody GraphDtos.ImpactRequest request
    ) {
        return ResponseEntity.ok(queryService.analyzeImpact(analysisId, request));
    }

    @GetMapping("/cycles")
    @Operation(summary = "Get circular dependency groups detected by iterative Tarjan SCC")
    public ResponseEntity<GraphDtos.CyclesResponse> getCycles(@PathVariable UUID analysisId) {
        return ResponseEntity.ok(queryService.getCycles(analysisId));
    }

    @GetMapping("/components")
    @Operation(summary = "Get all strongly connected components computed by Tarjan SCC")
    public ResponseEntity<List<GraphDtos.SccComponentDto>> getComponents(
            @PathVariable UUID analysisId,
            @RequestParam(defaultValue = "false") boolean cyclicOnly
    ) {
        return ResponseEntity.ok(queryService.getComponents(analysisId, cyclicOnly));
    }

    @GetMapping("/topological-order")
    @Operation(summary = "Get Kahn topological ordering (DEPENDENCY_FIRST) when acyclic, or blocked files when cyclic")
    public ResponseEntity<GraphDtos.TopologicalOrderResponse> getTopologicalOrder(@PathVariable UUID analysisId) {
        return ResponseEntity.ok(queryService.getTopologicalOrder(analysisId));
    }
}
