package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves raw module specifiers extracted by the JS/TS parser into internal project files,
 * external packages, unresolved local imports, or unsupported dynamic imports.
 *
 * <p>Resolution order for local/alias candidates:</p>
 * <ol>
 *   <li>Exact path match.</li>
 *   <li>TypeScript ESM extension swap ({@code .js -> .ts/.tsx}, {@code .mjs -> .mts}, {@code .cjs -> .cts}).</li>
 *   <li>Supported extension fallback ({@code .ts, .tsx, .mts, .cts, .js, .jsx, .mjs, .cjs}).</li>
 *   <li>Directory index file ({@code <candidate>/index.<ext>}).</li>
 * </ol>
 */
public final class DependencyResolver {

    public static final List<String> SUPPORTED_EXTENSIONS = List.of(
            ".ts", ".tsx", ".mts", ".cts", ".js", ".jsx", ".mjs", ".cjs"
    );

    private final Map<String, String> pathToFileId;
    private final TsConfigPaths tsConfigPaths;

    public DependencyResolver(Map<String, String> pathToFileId, TsConfigPaths tsConfigPaths) {
        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : pathToFileId.entrySet()) {
            normalized.put(normalizePath(entry.getKey()), entry.getValue());
        }
        this.pathToFileId = Map.copyOf(normalized);
        this.tsConfigPaths = tsConfigPaths == null ? TsConfigPaths.empty() : tsConfigPaths;
    }

    public DependencyResolver(Map<String, String> pathToFileId) {
        this(pathToFileId, TsConfigPaths.empty());
    }

    public ResolvedDependency resolve(String sourceFileId, String sourcePath, ParsedImport parsedImport) {
        String normalizedSource = normalizePath(sourcePath);
        String specifier = parsedImport.specifier();

        if (specifier == null
                || parsedImport.kind() == DependencyKind.DYNAMIC_COMPUTED
                || parsedImport.kind() == DependencyKind.REQUIRE_COMPUTED) {
            return new ResolvedDependency(
                    sourceFileId,
                    normalizedSource,
                    null,
                    null,
                    specifier == null ? "" : specifier,
                    parsedImport.kind(),
                    ResolutionStatus.UNSUPPORTED_DYNAMIC,
                    parsedImport.typeOnly(),
                    parsedImport.line(),
                    parsedImport.column()
            );
        }

        String trimmed = specifier.trim();
        if (isRelativeSpecifier(trimmed)) {
            Optional<String> candidateBase = resolveRelativeCandidate(normalizedSource, trimmed);
            if (candidateBase.isPresent()) {
                Optional<String> matchedPath = findMatchingFile(candidateBase.get());
                if (matchedPath.isPresent()) {
                    String targetPath = matchedPath.get();
                    return resolved(sourceFileId, normalizedSource, pathToFileId.get(targetPath), targetPath, trimmed, parsedImport);
                }
            }
            return unresolved(sourceFileId, normalizedSource, trimmed, parsedImport);
        }

        // Check tsconfig.json path aliases before treating as an external package.
        TsConfigPaths.AliasMatch aliasMatch = tsConfigPaths.match(trimmed);
        if (aliasMatch.matchedExplicitAlias()) {
            for (String aliasCandidate : aliasMatch.candidates()) {
                Optional<String> normalizedCandidate = normalizeSegments(aliasCandidate);
                if (normalizedCandidate.isPresent()) {
                    Optional<String> matchedPath = findMatchingFile(normalizedCandidate.get());
                    if (matchedPath.isPresent()) {
                        String targetPath = matchedPath.get();
                        return resolved(sourceFileId, normalizedSource, pathToFileId.get(targetPath), targetPath, trimmed, parsedImport);
                    }
                }
            }
            return unresolved(sourceFileId, normalizedSource, trimmed, parsedImport);
        }

        // Also check baseUrl-relative resolution when configured (only mark resolved if found; otherwise external).
        if (!tsConfigPaths.baseUrl().isEmpty()) {
            String baseCandidate = tsConfigPaths.baseUrl() + "/" + trimmed;
            Optional<String> normalizedCandidate = normalizeSegments(baseCandidate);
            if (normalizedCandidate.isPresent()) {
                Optional<String> matchedPath = findMatchingFile(normalizedCandidate.get());
                if (matchedPath.isPresent()) {
                    String targetPath = matchedPath.get();
                    return resolved(sourceFileId, normalizedSource, pathToFileId.get(targetPath), targetPath, trimmed, parsedImport);
                }
            }
        }

        return new ResolvedDependency(
                sourceFileId,
                normalizedSource,
                null,
                null,
                trimmed,
                parsedImport.kind(),
                ResolutionStatus.EXTERNAL,
                parsedImport.typeOnly(),
                parsedImport.line(),
                parsedImport.column()
        );
    }

    public static boolean isRelativeSpecifier(String specifier) {
        return specifier.startsWith("./")
                || specifier.startsWith("../")
                || specifier.equals(".")
                || specifier.equals("..")
                || specifier.startsWith("/");
    }

    public static String normalizePath(String rawPath) {
        String normalized = rawPath.replace('\\', '/').trim();
        while (normalized.startsWith("./")) {
            normalized = normalized.substring(2);
        }
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return normalized;
    }

    private Optional<String> resolveRelativeCandidate(String sourcePath, String specifier) {
        String raw;
        if (specifier.startsWith("/")) {
            raw = specifier.substring(1);
        } else {
            int lastSlash = sourcePath.lastIndexOf('/');
            String sourceDir = lastSlash >= 0 ? sourcePath.substring(0, lastSlash) : "";
            raw = sourceDir.isEmpty() ? specifier : sourceDir + "/" + specifier;
        }
        return normalizeSegments(raw);
    }

    private Optional<String> normalizeSegments(String rawPath) {
        String[] parts = rawPath.replace('\\', '/').split("/");
        Deque<String> stack = new ArrayDeque<>();
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".")) {
                continue;
            }
            if (part.equals("..")) {
                if (stack.isEmpty()) {
                    return Optional.empty(); // Escapes project root.
                }
                stack.removeLast();
            } else {
                stack.addLast(part);
            }
        }
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(String.join("/", stack));
    }

    private Optional<String> findMatchingFile(String baseCandidate) {
        // 1. Exact path match.
        if (pathToFileId.containsKey(baseCandidate)) {
            return Optional.of(baseCandidate);
        }

        // 2. TypeScript NodeNext ESM extension swap (.js -> .ts/.tsx, .mjs -> .mts, .cjs -> .cts).
        for (String swapped : tsExtensionSwaps(baseCandidate)) {
            if (pathToFileId.containsKey(swapped)) {
                return Optional.of(swapped);
            }
        }

        // 3. Extension fallback.
        for (String ext : SUPPORTED_EXTENSIONS) {
            String withExt = baseCandidate + ext;
            if (pathToFileId.containsKey(withExt)) {
                return Optional.of(withExt);
            }
        }

        // 4. Directory index resolution.
        String dirPrefix = baseCandidate.endsWith("/") ? baseCandidate : baseCandidate + "/";
        for (String ext : SUPPORTED_EXTENSIONS) {
            String indexCandidate = dirPrefix + "index" + ext;
            if (pathToFileId.containsKey(indexCandidate)) {
                return Optional.of(indexCandidate);
            }
        }

        return Optional.empty();
    }

    private List<String> tsExtensionSwaps(String path) {
        List<String> swaps = new ArrayList<>();
        if (path.endsWith(".js")) {
            String stem = path.substring(0, path.length() - 3);
            swaps.add(stem + ".ts");
            swaps.add(stem + ".tsx");
        } else if (path.endsWith(".jsx")) {
            String stem = path.substring(0, path.length() - 4);
            swaps.add(stem + ".tsx");
        } else if (path.endsWith(".mjs")) {
            swaps.add(path.substring(0, path.length() - 4) + ".mts");
        } else if (path.endsWith(".cjs")) {
            swaps.add(path.substring(0, path.length() - 4) + ".cts");
        }
        return swaps;
    }

    private ResolvedDependency resolved(
            String sourceFileId,
            String sourcePath,
            String targetFileId,
            String targetPath,
            String specifier,
            ParsedImport parsedImport
    ) {
        return new ResolvedDependency(
                sourceFileId,
                sourcePath,
                targetFileId,
                targetPath,
                specifier,
                parsedImport.kind(),
                ResolutionStatus.RESOLVED,
                parsedImport.typeOnly(),
                parsedImport.line(),
                parsedImport.column()
        );
    }

    private ResolvedDependency unresolved(
            String sourceFileId,
            String sourcePath,
            String specifier,
            ParsedImport parsedImport
    ) {
        return new ResolvedDependency(
                sourceFileId,
                sourcePath,
                null,
                null,
                specifier,
                parsedImport.kind(),
                ResolutionStatus.UNRESOLVED,
                parsedImport.typeOnly(),
                parsedImport.line(),
                parsedImport.column()
        );
    }
}
