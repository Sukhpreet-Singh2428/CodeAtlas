package com.codeatlas.api.persistence.entity;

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

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "analyses")
public class AnalysisEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private ProjectEntity project;

    @Column(name = "snapshot_number", nullable = false)
    private int snapshotNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private AnalysisStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "current_stage", nullable = false, length = 40)
    private PipelineStage currentStage;

    @Column(name = "archive_filename", length = 255)
    private String archiveFilename;

    @Column(name = "archive_size_bytes", nullable = false)
    private long archiveSizeBytes;

    @Column(name = "processed_files", nullable = false)
    private int processedFiles;

    @Column(name = "total_files", nullable = false)
    private int totalFiles;

    @Column(name = "parsed_files", nullable = false)
    private int parsedFiles;

    @Column(name = "warning_files", nullable = false)
    private int warningFiles;

    @Column(name = "failed_files", nullable = false)
    private int failedFiles;

    @Column(name = "total_dependencies", nullable = false)
    private int totalDependencies;

    @Column(name = "resolved_dependencies", nullable = false)
    private int resolvedDependencies;

    @Column(name = "external_dependencies", nullable = false)
    private int externalDependencies;

    @Column(name = "unresolved_dependencies", nullable = false)
    private int unresolvedDependencies;

    @Column(name = "unsupported_dynamic_dependencies", nullable = false)
    private int unsupportedDynamicDependencies;

    @Column(name = "scc_count", nullable = false)
    private int sccCount;

    @Column(name = "circular_group_count", nullable = false)
    private int circularGroupCount;

    @Column(name = "files_in_cycles_count", nullable = false)
    private int filesInCyclesCount;

    @Column(name = "is_acyclic")
    private Boolean acyclic;

    @Column(name = "duration_ms")
    private Long durationMs;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AnalysisEntity() {
    }

    public AnalysisEntity(UUID id, ProjectEntity project, int snapshotNumber, String archiveFilename, long archiveSizeBytes) {
        this.id = id;
        this.project = project;
        this.snapshotNumber = snapshotNumber;
        this.status = AnalysisStatus.QUEUED;
        this.currentStage = PipelineStage.ARCHIVE_VALIDATION;
        this.archiveFilename = archiveFilename;
        this.archiveSizeBytes = archiveSizeBytes;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public UUID getId() { return id; }
    public ProjectEntity getProject() { return project; }
    public int getSnapshotNumber() { return snapshotNumber; }
    public AnalysisStatus getStatus() { return status; }
    public void setStatus(AnalysisStatus status) { this.status = status; }
    public PipelineStage getCurrentStage() { return currentStage; }
    public void setCurrentStage(PipelineStage currentStage) { this.currentStage = currentStage; }
    public String getArchiveFilename() { return archiveFilename; }
    public long getArchiveSizeBytes() { return archiveSizeBytes; }
    public int getProcessedFiles() { return processedFiles; }
    public void setProcessedFiles(int processedFiles) { this.processedFiles = processedFiles; }
    public int getTotalFiles() { return totalFiles; }
    public void setTotalFiles(int totalFiles) { this.totalFiles = totalFiles; }
    public int getParsedFiles() { return parsedFiles; }
    public void setParsedFiles(int parsedFiles) { this.parsedFiles = parsedFiles; }
    public int getWarningFiles() { return warningFiles; }
    public void setWarningFiles(int warningFiles) { this.warningFiles = warningFiles; }
    public int getFailedFiles() { return failedFiles; }
    public void setFailedFiles(int failedFiles) { this.failedFiles = failedFiles; }
    public int getTotalDependencies() { return totalDependencies; }
    public void setTotalDependencies(int totalDependencies) { this.totalDependencies = totalDependencies; }
    public int getResolvedDependencies() { return resolvedDependencies; }
    public void setResolvedDependencies(int resolvedDependencies) { this.resolvedDependencies = resolvedDependencies; }
    public int getExternalDependencies() { return externalDependencies; }
    public void setExternalDependencies(int externalDependencies) { this.externalDependencies = externalDependencies; }
    public int getUnresolvedDependencies() { return unresolvedDependencies; }
    public void setUnresolvedDependencies(int unresolvedDependencies) { this.unresolvedDependencies = unresolvedDependencies; }
    public int getUnsupportedDynamicDependencies() { return unsupportedDynamicDependencies; }
    public void setUnsupportedDynamicDependencies(int unsupportedDynamicDependencies) { this.unsupportedDynamicDependencies = unsupportedDynamicDependencies; }
    public int getSccCount() { return sccCount; }
    public void setSccCount(int sccCount) { this.sccCount = sccCount; }
    public int getCircularGroupCount() { return circularGroupCount; }
    public void setCircularGroupCount(int circularGroupCount) { this.circularGroupCount = circularGroupCount; }
    public int getFilesInCyclesCount() { return filesInCyclesCount; }
    public void setFilesInCyclesCount(int filesInCyclesCount) { this.filesInCyclesCount = filesInCyclesCount; }
    public Boolean getAcyclic() { return acyclic; }
    public void setAcyclic(Boolean acyclic) { this.acyclic = acyclic; }
    public Long getDurationMs() { return durationMs; }
    public void setDurationMs(Long durationMs) { this.durationMs = durationMs; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
