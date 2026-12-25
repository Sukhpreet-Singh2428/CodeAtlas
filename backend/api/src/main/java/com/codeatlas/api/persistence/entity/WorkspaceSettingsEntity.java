package com.codeatlas.api.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "workspace_settings")
public class WorkspaceSettingsEntity {

    public static final short SINGLETON_ID = 1;

    @Id
    private short id = SINGLETON_ID;

    @Column(name = "ignored_directories", nullable = false, columnDefinition = "TEXT")
    private String ignoredDirectories;

    @Column(name = "ignored_file_patterns", nullable = false, columnDefinition = "TEXT")
    private String ignoredFilePatterns;

    @Column(name = "supported_extensions", nullable = false, columnDefinition = "TEXT")
    private String supportedExtensions;

    @Column(name = "max_archive_size_mb", nullable = false)
    private int maxArchiveSizeMb;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkspaceSettingsEntity() {
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public short getId() { return id; }
    public String getIgnoredDirectories() { return ignoredDirectories; }
    public void setIgnoredDirectories(String ignoredDirectories) { this.ignoredDirectories = ignoredDirectories; }
    public String getIgnoredFilePatterns() { return ignoredFilePatterns; }
    public void setIgnoredFilePatterns(String ignoredFilePatterns) { this.ignoredFilePatterns = ignoredFilePatterns; }
    public String getSupportedExtensions() { return supportedExtensions; }
    public void setSupportedExtensions(String supportedExtensions) { this.supportedExtensions = supportedExtensions; }
    public int getMaxArchiveSizeMb() { return maxArchiveSizeMb; }
    public void setMaxArchiveSizeMb(int maxArchiveSizeMb) { this.maxArchiveSizeMb = maxArchiveSizeMb; }
    public Instant getUpdatedAt() { return updatedAt; }
}
