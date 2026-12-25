package com.codeatlas.api.dto;

import com.codeatlas.api.persistence.entity.IssueSeverity;
import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;
import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedExport;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class FileDtos {

    private FileDtos() {
    }

    public record SourceFileSummaryResponse(
            UUID id,
            String relativePath,
            String folder,
            String fileName,
            String language,
            String extension,
            long sizeBytes,
            int lineCount,
            ParseStatus parseStatus,
            boolean inCycle,
            Integer sccIndex,
            int outgoingCount,
            int incomingCount,
            int unresolvedCount
    ) {
    }

    public record SourceFileDetailResponse(
            UUID id,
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
            Integer sccIndex,
            int outgoingCount,
            int incomingCount,
            int unresolvedCount,
            List<ParsedExport> exports,
            List<IssueResponse> issues
    ) {
    }

    public record DependencyRecordResponse(
            UUID id,
            UUID sourceFileId,
            String sourcePath,
            UUID targetFileId,
            String targetPath,
            String originalSpecifier,
            DependencyKind dependencyType,
            ResolutionStatus resolutionStatus,
            boolean typeOnly,
            int sourceLine,
            int sourceColumn,
            boolean cycleEdge
    ) {
    }

    public record IssueResponse(
            UUID id,
            String issueType,
            IssueSeverity severity,
            String filePath,
            int lineNumber,
            int columnNumber,
            String message,
            Instant createdAt
    ) {
    }
}
