package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyEdge;
import com.codeatlas.core.graph.DependencyGraph;
import com.codeatlas.core.graph.FileNode;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Converts parsed JS/TS file facts into a {@link DependencyGraph} plus classified
 * external/unresolved/dynamic dependency records and aggregated issues.
 */
public final class GraphBuilder {

    private GraphBuilder() {
    }

    public static GraphAssemblyResult build(
            List<ParsedFileResult> parsedFiles,
            TsConfigPaths tsConfigPaths
    ) {
        return build(parsedFiles, tsConfigPaths, path -> path);
    }

    public static GraphAssemblyResult build(
            List<ParsedFileResult> parsedFiles,
            TsConfigPaths tsConfigPaths,
            Function<String, String> fileIdFactory
    ) {
        Objects.requireNonNull(parsedFiles, "parsedFiles must not be null");
        Objects.requireNonNull(fileIdFactory, "fileIdFactory must not be null");

        Map<String, String> pathToFileId = new LinkedHashMap<>();
        DependencyGraph.Builder graphBuilder = DependencyGraph.builder();
        List<ParsedIssue> allIssues = new ArrayList<>();

        for (ParsedFileResult file : parsedFiles) {
            String normalizedPath = DependencyResolver.normalizePath(file.relativePath());
            String fileId = fileIdFactory.apply(normalizedPath);
            pathToFileId.put(normalizedPath, fileId);

            FileNode base = FileNode.of(fileId, normalizedPath);
            FileNode node = new FileNode(
                    base.id(),
                    base.relativePath(),
                    base.folder(),
                    base.language(),
                    base.extension(),
                    file.sizeBytes(),
                    file.lineCount()
            );
            graphBuilder.addNode(node);

            for (ParsedIssue issue : file.issues()) {
                allIssues.add(issue);
            }
        }

        DependencyResolver resolver = new DependencyResolver(pathToFileId, tsConfigPaths);
        List<ResolvedDependency> allDependencies = new ArrayList<>();
        int resolvedCount = 0;
        int externalCount = 0;
        int unresolvedCount = 0;
        int unsupportedDynamicCount = 0;

        for (ParsedFileResult file : parsedFiles) {
            String sourcePath = DependencyResolver.normalizePath(file.relativePath());
            String sourceId = pathToFileId.get(sourcePath);

            for (ParsedImport parsedImport : file.imports()) {
                ResolvedDependency dep = resolver.resolve(sourceId, sourcePath, parsedImport);
                allDependencies.add(dep);

                switch (dep.status()) {
                    case RESOLVED -> {
                        resolvedCount++;
                        graphBuilder.addEdge(new DependencyEdge(
                                dep.sourceFileId(),
                                dep.targetFileId(),
                                dep.originalSpecifier(),
                                dep.kind(),
                                dep.typeOnly(),
                                dep.sourceLine(),
                                dep.sourceColumn()
                        ));
                    }
                    case EXTERNAL -> externalCount++;
                    case UNRESOLVED -> {
                        unresolvedCount++;
                        allIssues.add(new ParsedIssue(
                                "UNRESOLVED_IMPORT",
                                "WARNING",
                                sourcePath,
                                dep.sourceLine(),
                                dep.sourceColumn(),
                                "Could not resolve local/alias import '" + dep.originalSpecifier() + "'."
                        ));
                    }
                    case UNSUPPORTED_DYNAMIC -> unsupportedDynamicCount++;
                }
            }
        }

        return new GraphAssemblyResult(
                graphBuilder.build(),
                allDependencies,
                parsedFiles,
                allIssues,
                resolvedCount,
                externalCount,
                unresolvedCount,
                unsupportedDynamicCount
        );
    }
}
