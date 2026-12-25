package com.codeatlas.api.persistence.entity;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "dependencies")
public class DependencyEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_id", nullable = false)
    private AnalysisEntity analysis;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_file_id", nullable = false)
    private SourceFileEntity sourceFile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_file_id")
    private SourceFileEntity targetFile;

    @Column(name = "original_specifier", nullable = false, length = 1024)
    private String originalSpecifier;

    @Enumerated(EnumType.STRING)
    @Column(name = "dependency_type", nullable = false, length = 32)
    private DependencyKind dependencyType;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution_status", nullable = false, length = 32)
    private ResolutionStatus resolutionStatus;

    @Column(name = "is_type_only", nullable = false)
    private boolean typeOnly;

    @Column(name = "source_line", nullable = false)
    private int sourceLine;

    @Column(name = "source_column", nullable = false)
    private int sourceColumn;

    @Column(name = "is_cycle_edge", nullable = false)
    private boolean cycleEdge;

    protected DependencyEntity() {
    }

    public DependencyEntity(
            UUID id,
            AnalysisEntity analysis,
            SourceFileEntity sourceFile,
            SourceFileEntity targetFile,
            String originalSpecifier,
            DependencyKind dependencyType,
            ResolutionStatus resolutionStatus,
            boolean typeOnly,
            int sourceLine,
            int sourceColumn,
            boolean cycleEdge
    ) {
        this.id = id;
        this.analysis = analysis;
        this.sourceFile = sourceFile;
        this.targetFile = targetFile;
        this.originalSpecifier = originalSpecifier == null ? "" : originalSpecifier;
        this.dependencyType = dependencyType;
        this.resolutionStatus = resolutionStatus;
        this.typeOnly = typeOnly;
        this.sourceLine = sourceLine;
        this.sourceColumn = sourceColumn;
        this.cycleEdge = cycleEdge;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public UUID getId() { return id; }
    public AnalysisEntity getAnalysis() { return analysis; }
    public SourceFileEntity getSourceFile() { return sourceFile; }
    public SourceFileEntity getTargetFile() { return targetFile; }
    public String getOriginalSpecifier() { return originalSpecifier; }
    public DependencyKind getDependencyType() { return dependencyType; }
    public ResolutionStatus getResolutionStatus() { return resolutionStatus; }
    public boolean isTypeOnly() { return typeOnly; }
    public int getSourceLine() { return sourceLine; }
    public int getSourceColumn() { return sourceColumn; }
    public boolean isCycleEdge() { return cycleEdge; }
}
