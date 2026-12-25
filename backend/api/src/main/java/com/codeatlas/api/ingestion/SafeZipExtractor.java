package com.codeatlas.api.ingestion;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.regex.Pattern;

/**
 * Validates and safely extracts untrusted ZIP archives into an isolated directory.
 *
 * <p>Protections enforced:</p>
 * <ul>
 *   <li>ZIP magic-byte header verification.</li>
 *   <li>Compressed archive size, entry count, single-file size, total extracted size,
 *       and compression-ratio (ZIP-bomb) limits.</li>
 *   <li>Canonical path prefix verification rejecting ZIP Slip / path traversal,
 *       absolute paths, Windows drive letters, and null bytes.</li>
 *   <li>POSIX symlink rejection using Apache Commons Compress {@link ZipArchiveEntry#isUnixSymlink()}.</li>
 *   <li>Never executes archive contents.</li>
 * </ul>
 */
@Component
public class SafeZipExtractor {

    private static final Pattern DRIVE_LETTER_PATTERN = Pattern.compile("^[a-zA-Z]:.*");
    private static final int BUFFER_SIZE = 8192;

    private final ArchiveSecurityProperties properties;

    public SafeZipExtractor(ArchiveSecurityProperties properties) {
        this.properties = properties;
    }

    public ExtractionSummary validateAndExtract(Path archivePath, Path targetDirectory) {
        validateArchiveFile(archivePath);

        try {
            Files.createDirectories(targetDirectory);
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "EXTRACTION_FAILED", HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to initialize isolated extraction directory.", ex);
        }

        Path canonicalRoot;
        try {
            canonicalRoot = targetDirectory.toRealPath();
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "EXTRACTION_FAILED", HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to resolve extraction root path.", ex);
        }

        int entryCount = 0;
        int extractedFiles = 0;
        long totalExtractedBytes = 0L;

        try (ZipFile zipFile = ZipFile.builder().setFile(archivePath.toFile()).get()) {
            Enumeration<ZipArchiveEntry> entries = zipFile.getEntries();
            while (entries.hasMoreElements()) {
                ZipArchiveEntry entry = entries.nextElement();
                entryCount++;
                if (entryCount > properties.getMaxEntryCount()) {
                    throw new ArchiveSecurityException(
                            "ARCHIVE_TOO_MANY_ENTRIES", HttpStatus.PAYLOAD_TOO_LARGE,
                            "Archive exceeds maximum entry count of " + properties.getMaxEntryCount() + ".");
                }

                String rawName = entry.getName();
                validateEntryName(rawName);

                if (entry.isUnixSymlink()) {
                    throw new ArchiveSecurityException(
                            "SYMLINK_REJECTED", HttpStatus.BAD_REQUEST,
                            "Archive contains a symbolic link entry, which is not permitted: " + rawName);
                }

                Path resolved = canonicalRoot.resolve(rawName.replace('\\', '/')).normalize();
                if (!resolved.startsWith(canonicalRoot)) {
                    throw new ArchiveSecurityException(
                            "PATH_TRAVERSAL_REJECTED", HttpStatus.BAD_REQUEST,
                            "Archive entry attempts path traversal outside extraction root: " + rawName);
                }

                if (entry.isDirectory()) {
                    Files.createDirectories(resolved);
                    continue;
                }

                Path parent = resolved.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }

                long entryBytes = copyBounded(zipFile, entry, resolved, totalExtractedBytes);
                totalExtractedBytes += entryBytes;
                extractedFiles++;
            }
        } catch (ArchiveSecurityException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE", HttpStatus.BAD_REQUEST,
                    "Uploaded file is not a valid or readable ZIP archive.", ex);
        }

        return new ExtractionSummary(entryCount, extractedFiles, totalExtractedBytes);
    }

    private void validateArchiveFile(Path archivePath) {
        if (archivePath == null || !Files.isRegularFile(archivePath)) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE", HttpStatus.BAD_REQUEST, "Uploaded archive file is missing or unreadable.");
        }

        long archiveSize;
        try {
            archiveSize = Files.size(archivePath);
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE", HttpStatus.BAD_REQUEST, "Unable to inspect archive size.", ex);
        }

        if (archiveSize == 0) {
            throw new ArchiveSecurityException(
                    "EMPTY_ARCHIVE", HttpStatus.BAD_REQUEST, "Uploaded archive is empty.");
        }
        if (archiveSize > properties.getMaxArchiveSizeBytes()) {
            long maxMb = properties.getMaxArchiveSizeBytes() / (1024 * 1024);
            throw new ArchiveSecurityException(
                    "ARCHIVE_TOO_LARGE", HttpStatus.PAYLOAD_TOO_LARGE,
                    "Uploaded archive exceeds maximum allowed size of " + maxMb + " MB.");
        }

        byte[] header = new byte[4];
        try (InputStream in = Files.newInputStream(archivePath)) {
            int read = in.read(header);
            boolean validZipMagic = read == 4
                    && header[0] == 'P' && header[1] == 'K'
                    && ((header[2] == 3 && header[3] == 4)
                    || (header[2] == 5 && header[3] == 6)
                    || (header[2] == 7 && header[3] == 8));
            if (!validZipMagic) {
                throw new ArchiveSecurityException(
                        "INVALID_ARCHIVE_FORMAT", HttpStatus.BAD_REQUEST,
                        "Uploaded file does not have a valid ZIP archive header.");
            }
        } catch (ArchiveSecurityException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE", HttpStatus.BAD_REQUEST, "Unable to read archive header.", ex);
        }
    }

    private void validateEntryName(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE_ENTRY", HttpStatus.BAD_REQUEST, "Archive contains an empty entry name.");
        }
        if (rawName.indexOf('\0') >= 0) {
            throw new ArchiveSecurityException(
                    "INVALID_ARCHIVE_ENTRY", HttpStatus.BAD_REQUEST, "Archive entry contains a null byte.");
        }
        String normalized = rawName.replace('\\', '/');
        if (normalized.startsWith("/") || DRIVE_LETTER_PATTERN.matcher(rawName).matches()) {
            throw new ArchiveSecurityException(
                    "PATH_TRAVERSAL_REJECTED", HttpStatus.BAD_REQUEST,
                    "Archive entry uses an absolute path: " + rawName);
        }
        for (String segment : normalized.split("/")) {
            if ("..".equals(segment)) {
                throw new ArchiveSecurityException(
                        "PATH_TRAVERSAL_REJECTED", HttpStatus.BAD_REQUEST,
                        "Archive entry contains parent directory traversal ('..'): " + rawName);
            }
        }
    }

    private long copyBounded(ZipFile zipFile, ZipArchiveEntry entry, Path destination, long alreadyExtracted)
            throws IOException {
        long compressedSize = entry.getCompressedSize();
        long entryBytes = 0L;
        byte[] buffer = new byte[BUFFER_SIZE];

        try (InputStream in = zipFile.getInputStream(entry);
             OutputStream out = Files.newOutputStream(destination)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                entryBytes += read;
                if (entryBytes > properties.getMaxSingleFileSizeBytes()) {
                    throw new ArchiveSecurityException(
                            "FILE_TOO_LARGE", HttpStatus.PAYLOAD_TOO_LARGE,
                            "Archive entry exceeds maximum single-file size limit: " + entry.getName());
                }
                if (alreadyExtracted + entryBytes > properties.getMaxExtractedSizeBytes()) {
                    throw new ArchiveSecurityException(
                            "EXTRACTED_SIZE_EXCEEDED", HttpStatus.PAYLOAD_TOO_LARGE,
                            "Extracted archive contents exceed maximum allowed total size.");
                }
                if (compressedSize > 0 && entryBytes > 1024) {
                    double ratio = (double) entryBytes / compressedSize;
                    if (ratio > properties.getMaxCompressionRatio()) {
                        throw new ArchiveSecurityException(
                                "ZIP_BOMB_DETECTED", HttpStatus.PAYLOAD_TOO_LARGE,
                                "Archive entry exceeds maximum compression ratio limit: " + entry.getName());
                    }
                }
                out.write(buffer, 0, read);
            }
        }
        return entryBytes;
    }

    public record ExtractionSummary(int entryCount, int extractedFiles, long totalExtractedBytes) {
    }
}
