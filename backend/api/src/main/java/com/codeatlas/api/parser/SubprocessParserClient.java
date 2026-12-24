package com.codeatlas.api.parser;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.resolver.ParseStatus;
import com.codeatlas.core.resolver.ParsedExport;
import com.codeatlas.core.resolver.ParsedFileResult;
import com.codeatlas.core.resolver.ParsedImport;
import com.codeatlas.core.resolver.ParsedIssue;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Invokes the isolated Node.js + @babel/parser CLI once per analysis batch over stdin/stdout JSON.
 */
@Component
public class SubprocessParserClient implements ParserClient {

    private static final String SCHEMA_VERSION = "1.0";

    private final ObjectMapper objectMapper;
    private final String nodeBinary;
    private final String parserScriptPath;
    private final long timeoutSeconds;

    public SubprocessParserClient(
            ObjectMapper objectMapper,
            @Value("${codeatlas.parser.node-binary:node}") String nodeBinary,
            @Value("${codeatlas.parser.script-path:../parser-service/dist/src/cli.js}") String parserScriptPath,
            @Value("${codeatlas.parser.timeout-seconds:120}") long timeoutSeconds
    ) {
        this.objectMapper = objectMapper;
        this.nodeBinary = nodeBinary;
        this.parserScriptPath = parserScriptPath;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public List<ParsedFileResult> parseFiles(List<ParserFileInput> files) {
        if (files == null || files.isEmpty()) {
            return List.of();
        }

        Path script = resolveScriptPath();
        if (!Files.exists(script)) {
            throw new ParserException("Parser script not found at: " + script.toAbsolutePath());
        }

        BatchRequest payload = new BatchRequest(
                SCHEMA_VERSION,
                files.stream()
                        .map(f -> new BatchFile(f.relativePath(), f.absolutePath().toAbsolutePath().toString(), f.extension()))
                        .toList(),
                new BatchOptions(true, true)
        );

        ProcessBuilder pb = new ProcessBuilder(nodeBinary, script.toAbsolutePath().toString());
        Process process;
        try {
            process = pb.start();
        } catch (IOException ex) {
            throw new ParserException("Failed to launch parser process using '" + nodeBinary + "'", ex);
        }

        // Read stdout and stderr concurrently to prevent pipe-buffer deadlocks on large batches.
        CompletableFuture<String> stdoutFuture = CompletableFuture.supplyAsync(() -> readStream(process.getInputStream()));
        CompletableFuture<String> stderrFuture = CompletableFuture.supplyAsync(() -> readStream(process.getErrorStream()));

        try (OutputStream stdin = process.getOutputStream()) {
            objectMapper.writeValue(stdin, payload);
            stdin.flush();
        } catch (IOException ex) {
            process.destroyForcibly();
            throw new ParserException("Failed to write batch request to parser stdin", ex);
        }

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new ParserException("Interrupted while waiting for parser subprocess", ex);
        }

        if (!finished) {
            process.destroyForcibly();
            throw new ParserException("Parser subprocess timed out after " + timeoutSeconds + " seconds");
        }

        String stdout = awaitFuture(stdoutFuture, "stdout");
        String stderr = awaitFuture(stderrFuture, "stderr");

        if (process.exitValue() != 0) {
            String trimmedErr = stderr == null ? "" : stderr.strip();
            throw new ParserException("Parser subprocess exited with code " + process.exitValue()
                    + (trimmedErr.isEmpty() ? "" : ": " + trimmedErr));
        }

        BatchResponse response;
        try {
            response = objectMapper.readValue(stdout, BatchResponse.class);
        } catch (IOException ex) {
            throw new ParserException("Failed to parse JSON response from parser subprocess", ex);
        }

        if (!SCHEMA_VERSION.equals(response.schemaVersion())) {
            throw new ParserException("Unsupported parser response schemaVersion: " + response.schemaVersion());
        }

        List<ParsedFileResult> mapped = new ArrayList<>(response.results().size());
        for (RawFileResult raw : response.results()) {
            mapped.add(toDomain(raw));
        }
        return mapped;
    }

    private Path resolveScriptPath() {
        Path configured = Path.of(parserScriptPath);
        if (configured.isAbsolute() && Files.exists(configured)) {
            return configured;
        }
        if (Files.exists(configured)) {
            return configured.toAbsolutePath().normalize();
        }
        // Fallback when running from backend/ or backend/api/ during Maven tests.
        for (String fallback : List.of(
                "../../parser-service/dist/src/cli.js",
                "../parser-service/dist/src/cli.js",
                "parser-service/dist/src/cli.js"
        )) {
            Path candidate = Path.of(fallback).toAbsolutePath().normalize();
            if (Files.exists(candidate)) {
                return candidate;
            }
        }
        return configured.toAbsolutePath().normalize();
    }

    private ParsedFileResult toDomain(RawFileResult raw) {
        ParseStatus status = parseEnum(ParseStatus.class, raw.parseStatus(), ParseStatus.FAILED);
        List<ParsedExport> exports = raw.exports() == null ? List.of() : raw.exports().stream()
                .map(e -> new ParsedExport(e.name(), e.kind(), e.line(), e.column()))
                .toList();
        List<ParsedImport> imports = raw.imports() == null ? List.of() : raw.imports().stream()
                .map(i -> new ParsedImport(
                        i.specifier(),
                        parseEnum(DependencyKind.class, i.kind(), DependencyKind.ES_NAMED),
                        i.isTypeOnly(),
                        i.isDynamic(),
                        i.isStatic(),
                        i.line(),
                        i.column()
                ))
                .toList();
        List<ParsedIssue> issues = raw.issues() == null ? List.of() : raw.issues().stream()
                .map(iss -> new ParsedIssue(iss.type(), iss.severity(), raw.relativePath(), iss.line(), iss.column(), iss.message()))
                .toList();

        return new ParsedFileResult(
                raw.relativePath(),
                status,
                raw.lineCount(),
                0L,
                "",
                exports,
                imports,
                issues
        );
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> enumType, String value, E fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static String readStream(java.io.InputStream stream) {
        try {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new ParserException("Failed reading parser subprocess stream", ex);
        }
    }

    private static String awaitFuture(CompletableFuture<String> future, String streamName) {
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ParserException("Interrupted reading parser " + streamName, ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new ParserException("Failed reading parser " + streamName, ex);
        }
    }

    private record BatchRequest(String schemaVersion, List<BatchFile> files, BatchOptions options) {
    }

    private record BatchFile(String relativePath, String absolutePath, String extension) {
    }

    private record BatchOptions(boolean errorRecovery, boolean includeExports) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record BatchResponse(String schemaVersion, List<RawFileResult> results) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawFileResult(
            String relativePath,
            String parseStatus,
            int lineCount,
            List<RawExport> exports,
            List<RawImport> imports,
            List<RawIssue> issues
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawExport(String name, String kind, int line, int column) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawImport(
            String specifier,
            String kind,
            boolean isTypeOnly,
            boolean isDynamic,
            boolean isStatic,
            int line,
            int column
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record RawIssue(String type, String severity, int line, int column, String message) {
    }
}
