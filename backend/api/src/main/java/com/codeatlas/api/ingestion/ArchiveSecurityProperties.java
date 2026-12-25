package com.codeatlas.api.ingestion;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "codeatlas.upload")
public class ArchiveSecurityProperties {

    private long maxArchiveSizeBytes = 50L * 1024 * 1024;
    private long maxExtractedSizeBytes = 250L * 1024 * 1024;
    private long maxSingleFileSizeBytes = 2L * 1024 * 1024;
    private int maxEntryCount = 10_000;
    private int maxSourceFiles = 5_000;
    private double maxCompressionRatio = 100.0;
    private String tempDir = "";

    public long getMaxArchiveSizeBytes() { return maxArchiveSizeBytes; }
    public void setMaxArchiveSizeBytes(long maxArchiveSizeBytes) { this.maxArchiveSizeBytes = maxArchiveSizeBytes; }

    public long getMaxExtractedSizeBytes() { return maxExtractedSizeBytes; }
    public void setMaxExtractedSizeBytes(long maxExtractedSizeBytes) { this.maxExtractedSizeBytes = maxExtractedSizeBytes; }

    public long getMaxSingleFileSizeBytes() { return maxSingleFileSizeBytes; }
    public void setMaxSingleFileSizeBytes(long maxSingleFileSizeBytes) { this.maxSingleFileSizeBytes = maxSingleFileSizeBytes; }

    public int getMaxEntryCount() { return maxEntryCount; }
    public void setMaxEntryCount(int maxEntryCount) { this.maxEntryCount = maxEntryCount; }

    public int getMaxSourceFiles() { return maxSourceFiles; }
    public void setMaxSourceFiles(int maxSourceFiles) { this.maxSourceFiles = maxSourceFiles; }

    public double getMaxCompressionRatio() { return maxCompressionRatio; }
    public void setMaxCompressionRatio(double maxCompressionRatio) { this.maxCompressionRatio = maxCompressionRatio; }

    public String getTempDir() { return tempDir; }
    public void setTempDir(String tempDir) { this.tempDir = tempDir; }
}
