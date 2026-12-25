package com.codeatlas.api.persistence.entity;

public enum PipelineStage {
    ARCHIVE_VALIDATION(1, "Archive validation"),
    SOURCE_DISCOVERY(2, "Source-file discovery"),
    AST_PARSING(3, "AST parsing"),
    DEPENDENCY_EXTRACTION(4, "Dependency extraction"),
    IMPORT_RESOLUTION(5, "Import resolution"),
    GRAPH_CONSTRUCTION(6, "Graph construction"),
    GRAPH_ANALYSIS(7, "Graph analysis (SCC & cycles)"),
    REPORT_GENERATION(8, "Report generation");

    private final int order;
    private final String label;

    PipelineStage(int order, String label) {
        this.order = order;
        this.label = label;
    }

    public int getOrder() {
        return order;
    }

    public String getLabel() {
        return label;
    }
}
