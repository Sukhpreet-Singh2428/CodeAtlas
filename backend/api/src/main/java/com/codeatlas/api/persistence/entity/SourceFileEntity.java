package com.codeatlas.api.persistence.entity;

import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedExport;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "source_files")
public class SourceFileEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "analysis_id", nullable = false)
    private AnalysisEntity analysis;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scc_group_id")
    private SccGroupEntity sccGroup;

    @Column(name = "relative_path", nullable = false, length = 1024)
    private String relativePath;

    @Column(nullable = false, length = 1024)
    private String folder;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(nullable = false, length = 32)
    private String language;

    @Column(nullable = false, length = 16)
    private String extension;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "line_count", nullable = false)
    private int lineCount;

    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "parse_status", nullable = false, length = 32)
    private ParseStatus parseStatus;

    @Column(name = "in_cycle", nullable = false)
    private boolean inCycle;

    @Column(name = "outgoing_count", nullable = false)
    private int outgoingCount;

    @Column(name = "incoming_count", nullable = false)
    private int incomingCount;

    @Column(name = "unresolved_count", nullable = false)
    private int unresolvedCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "exports_json", nullable = false, columnDefinition = "jsonb")
    private List<ParsedExport> exports;

    protected SourceFileEntity() {
    }

    public SourceFileEntity(
            UUID id,
            AnalysisEntity analysis,
            SccGroupEntity sccGroup,
            String relativePath,
            String folder,
            String fileName,
            String language,
            String extension,
            long sizeBytes,
            int lineCount,
            String contentHash,
            ParseStatus parseStatus,
            boolean inCycle,
            int outgoingCount,
            int incomingCount,
            int unresolvedCount,
            List<ParsedExport> exports
    ) {
        this.id = id;
        this.analysis = analysis;
        this.sccGroup = sccGroup;
        this.relativePath = relativePath;
        this.folder = folder == null ? "" : folder;
        this.fileName = fileName;
        this.language = language;
        this.extension = extension;
        this.sizeBytes = sizeBytes;
        this.lineCount = lineCount;
        this.contentHash = contentHash == null ? "" : contentHash;
        this.parseStatus = parseStatus;
        this.inCycle = inCycle;
        this.outgoingCount = outgoingCount;
        this.incomingCount = incomingCount;
        this.unresolvedCount = unresolvedCount;
        this.exports = exports == null ? List.of() : List.copyOf(exports);
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
    }

    public UUID getId() { return id; }
    public AnalysisEntity getAnalysis() { return analysis; }
    public SccGroupEntity getSccGroup() { return sccGroup; }
    public String getRelativePath() { return relativePath; }
    public String getFolder() { return folder; }
    public String getFileName() { return fileName; }
    public String getLanguage() { return language; }
    public String getExtension() { return extension; }
    public long getSizeBytes() { return sizeBytes; }
    public int getLineCount() { return lineCount; }
    public String getContentHash() { return contentHash; }
    public ParseStatus getParseStatus() { return parseStatus; }
    public boolean isInCycle() { return inCycle; }
    public int getOutgoingCount() { return outgoingCount; }
    public int getIncomingCount() { return incomingCount; }
    public int getUnresolvedCount() { return unresolvedCount; }
    public List<ParsedExport> getExports() { return exports; }
}
