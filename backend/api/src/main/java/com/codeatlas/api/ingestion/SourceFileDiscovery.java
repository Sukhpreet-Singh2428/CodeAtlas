package com.codeatlas.api.ingestion;

import com.codeatlas.core.resolver.DependencyResolver;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Discovers supported JS/TS source files inside an extracted workspace directory while
 * applying ignore-directory rules, filename glob exclusions, symlink protection, and
 * single-top-level wrapper unwrapping (common for GitHub repository ZIPs).
 */
@Component
public class SourceFileDiscovery {

    public static final Set<String> DEFAULT_IGNORED_DIRS = Set.of(
            "node_modules", ".git", "dist", "build", "coverage", "vendor", ".next", "out", "__macosx"
    );

    private final ArchiveSecurityProperties properties;

    public SourceFileDiscovery(ArchiveSecurityProperties properties) {
        this.properties = properties;
    }

    public DiscoveryResult discover(
            Path extractedRoot,
            Set<String> ignoredDirectories,
            List<String> ignoredFilePatterns,
            Set<String> supportedExtensions
    ) {
        Path projectRoot = unwrapSingleTopLevelDirectory(extractedRoot);
        Set<String> effectiveIgnoredDirs = new HashSet<>();
        for (String dir : DEFAULT_IGNORED_DIRS) {
            effectiveIgnoredDirs.add(dir.toLowerCase(Locale.ROOT));
        }
        if (ignoredDirectories != null) {
            for (String dir : ignoredDirectories) {
                if (dir != null && !dir.isBlank()) {
                    effectiveIgnoredDirs.add(dir.trim().toLowerCase(Locale.ROOT));
                }
            }
        }

        List<Pattern> ignorePatterns = new ArrayList<>();
        if (ignoredFilePatterns != null) {
            for (String glob : ignoredFilePatterns) {
                if (glob != null && !glob.isBlank()) {
                    ignorePatterns.add(compileGlob(glob.trim()));
                }
            }
        }

        Set<String> effectiveExtensions = new HashSet<>();
        if (supportedExtensions == null || supportedExtensions.isEmpty()) {
            effectiveExtensions.addAll(DependencyResolver.SUPPORTED_EXTENSIONS);
        } else {
            for (String ext : supportedExtensions) {
                if (ext != null && !ext.isBlank()) {
                    String normalized = ext.trim().toLowerCase(Locale.ROOT);
                    effectiveExtensions.add(normalized.startsWith(".") ? normalized : "." + normalized);
                }
            }
        }

        List<DiscoveredSourceFile> discovered = new ArrayList<>();
        try {
            Files.walkFileTree(projectRoot, EnumSet.noneOf(FileVisitOption.class), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (dir.equals(projectRoot)) {
                        return FileVisitResult.CONTINUE;
                    }
                    if (attrs.isSymbolicLink()) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    String dirName = dir.getFileName().toString().toLowerCase(Locale.ROOT);
                    if (effectiveIgnoredDirs.contains(dirName)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (attrs.isSymbolicLink() || !attrs.isRegularFile()) {
                        return FileVisitResult.CONTINUE;
                    }
                    String fileName = file.getFileName().toString();
                    String relativePath = projectRoot.relativize(file).toString().replace('\\', '/');

                    if (matchesAny(fileName, relativePath, ignorePatterns)) {
                        return FileVisitResult.CONTINUE;
                    }

                    String extension = extractExtension(fileName).toLowerCase(Locale.ROOT);
                    if (!effectiveExtensions.contains(extension)) {
                        return FileVisitResult.CONTINUE;
                    }

                    if (discovered.size() >= properties.getMaxSourceFiles()) {
                        throw new ArchiveSecurityException(
                                "TOO_MANY_SOURCE_FILES", HttpStatus.PAYLOAD_TOO_LARGE,
                                "Project exceeds maximum supported source file count of " + properties.getMaxSourceFiles() + ".");
                    }

                    long size = attrs.size();
                    String hash = sha256Hex(file);
                    discovered.add(new DiscoveredSourceFile(relativePath, file, extension, size, hash));
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (ArchiveSecurityException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "DISCOVERY_FAILED", HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed while discovering source files in extracted archive.", ex);
        }

        if (discovered.isEmpty()) {
            throw new ArchiveSecurityException(
                    "NO_SOURCE_FILES", HttpStatus.UNPROCESSABLE_ENTITY,
                    "Archive contains no supported JavaScript or TypeScript source files. Check your ignored directory settings.");
        }

        discovered.sort(Comparator.comparing(DiscoveredSourceFile::relativePath));
        Path tsConfigPath = projectRoot.resolve("tsconfig.json");
        Optional<Path> tsConfig = Files.isRegularFile(tsConfigPath) && !Files.isSymbolicLink(tsConfigPath)
                ? Optional.of(tsConfigPath)
                : Optional.empty();

        return new DiscoveryResult(projectRoot, List.copyOf(discovered), tsConfig);
    }

    /**
     * Unwraps a single top-level wrapper folder (e.g., {@code my-repo-main/src/...}) when
     * no files sit directly at the archive root, ignoring macOS {@code __MACOSX} noise.
     */
    private Path unwrapSingleTopLevelDirectory(Path extractedRoot) {
        try (Stream<Path> children = Files.list(extractedRoot)) {
            List<Path> meaningful = children
                    .filter(p -> !p.getFileName().toString().equalsIgnoreCase("__MACOSX"))
                    .toList();
            if (meaningful.size() == 1 && Files.isDirectory(meaningful.get(0)) && !Files.isSymbolicLink(meaningful.get(0))) {
                return meaningful.get(0);
            }
        } catch (IOException ignored) {
            return extractedRoot;
        }
        return extractedRoot;
    }

    private static boolean matchesAny(String fileName, String relativePath, List<Pattern> patterns) {
        for (Pattern pattern : patterns) {
            if (pattern.matcher(fileName).matches() || pattern.matcher(relativePath).matches()) {
                return true;
            }
        }
        return false;
    }

    private static Pattern compileGlob(String glob) {
        StringBuilder regex = new StringBuilder("^");
        for (int i = 0; i < glob.length(); i++) {
            char c = glob.charAt(i);
            switch (c) {
                case '*' -> {
                    if (i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
                        regex.append(".*");
                        i++;
                    } else {
                        regex.append("[^/]*");
                    }
                }
                case '?' -> regex.append('.');
                case '.', '(', ')', '+', '|', '^', '$', '@', '%', '[', ']', '{', '}', '\\' ->
                        regex.append('\\').append(c);
                default -> regex.append(c);
            }
        }
        regex.append('$');
        return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE);
    }

    private static String extractExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot) : "";
    }

    private static String sha256Hex(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
        byte[] buffer = new byte[8192];
        try (InputStream in = new DigestInputStream(Files.newInputStream(file), digest)) {
            while (in.read(buffer) != -1) {
                // Consume stream to compute digest.
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    public record DiscoveryResult(
            Path projectRoot,
            List<DiscoveredSourceFile> sourceFiles,
            Optional<Path> tsConfigPath
    ) {
    }
}
