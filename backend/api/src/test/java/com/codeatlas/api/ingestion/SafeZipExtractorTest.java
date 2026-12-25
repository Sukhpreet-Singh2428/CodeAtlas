package com.codeatlas.api.ingestion;

import org.apache.commons.compress.archivers.zip.UnixStat;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafeZipExtractorTest {

    @TempDir
    Path tempDir;

    @Test
    void extractsValidArchiveSafely() throws IOException {
        Path zip = writeZip(Map.of(
                "src/index.ts", "export const ok = true;\n",
                "src/util/math.ts", "export const add = (a: number, b: number) => a + b;\n"
        ));
        Path dest = tempDir.resolve("out");

        SafeZipExtractor extractor = new SafeZipExtractor(new ArchiveSecurityProperties());
        SafeZipExtractor.ExtractionSummary summary = extractor.validateAndExtract(zip, dest);

        assertEquals(2, summary.extractedFiles());
        assertTrue(Files.isRegularFile(dest.resolve("src/index.ts")));
        assertTrue(Files.isRegularFile(dest.resolve("src/util/math.ts")));
    }

    @Test
    void rejectsNonZipAndEmptyFiles() throws IOException {
        SafeZipExtractor extractor = new SafeZipExtractor(new ArchiveSecurityProperties());

        Path empty = tempDir.resolve("empty.zip");
        Files.write(empty, new byte[0]);
        ArchiveSecurityException emptyEx = assertThrows(
                ArchiveSecurityException.class,
                () -> extractor.validateAndExtract(empty, tempDir.resolve("e"))
        );
        assertEquals("EMPTY_ARCHIVE", emptyEx.getErrorCode());

        Path fake = tempDir.resolve("fake.zip");
        Files.writeString(fake, "this is not a zip archive", StandardCharsets.UTF_8);
        ArchiveSecurityException fakeEx = assertThrows(
                ArchiveSecurityException.class,
                () -> extractor.validateAndExtract(fake, tempDir.resolve("f"))
        );
        assertEquals("INVALID_ARCHIVE_FORMAT", fakeEx.getErrorCode());
    }

    @Test
    void rejectsZipSlipAndAbsolutePaths() throws IOException {
        SafeZipExtractor extractor = new SafeZipExtractor(new ArchiveSecurityProperties());

        for (String maliciousName : new String[]{"../evil.ts", "src/../../evil.ts", "/etc/passwd", "C:\\evil.ts", "src/a\0b.ts"}) {
            Path zip = writeRawEntry(maliciousName, "bad");
            ArchiveSecurityException ex = assertThrows(
                    ArchiveSecurityException.class,
                    () -> extractor.validateAndExtract(zip, tempDir.resolve("slip-" + Math.abs(maliciousName.hashCode()))),
                    "Expected rejection for malicious entry: " + maliciousName
            );
            assertEquals(HttpStatus.BAD_REQUEST, ex.getHttpStatus());
            assertFalse(Files.exists(tempDir.resolve("evil.ts")));
        }
    }

    @Test
    void rejectsUnixSymlinkEntries() throws IOException {
        Path zip = tempDir.resolve("symlink.zip");
        try (ZipArchiveOutputStream zos = new ZipArchiveOutputStream(zip)) {
            ZipArchiveEntry link = new ZipArchiveEntry("src/link.ts");
            link.setUnixMode(UnixStat.LINK_FLAG | 0777);
            zos.putArchiveEntry(link);
            zos.write("/etc/passwd".getBytes(StandardCharsets.UTF_8));
            zos.closeArchiveEntry();
        }

        SafeZipExtractor extractor = new SafeZipExtractor(new ArchiveSecurityProperties());
        ArchiveSecurityException ex = assertThrows(
                ArchiveSecurityException.class,
                () -> extractor.validateAndExtract(zip, tempDir.resolve("sym-out"))
        );
        assertEquals("SYMLINK_REJECTED", ex.getErrorCode());
    }

    @Test
    void enforcesEntryCountAndCompressionRatioLimits() throws IOException {
        ArchiveSecurityProperties props = new ArchiveSecurityProperties();
        props.setMaxEntryCount(2);
        SafeZipExtractor entryLimited = new SafeZipExtractor(props);
        Path threeFiles = writeZip(Map.of("a.ts", "a", "b.ts", "b", "c.ts", "c"));
        ArchiveSecurityException entryEx = assertThrows(
                ArchiveSecurityException.class,
                () -> entryLimited.validateAndExtract(threeFiles, tempDir.resolve("lim"))
        );
        assertEquals("ARCHIVE_TOO_MANY_ENTRIES", entryEx.getErrorCode());

        ArchiveSecurityProperties bombProps = new ArchiveSecurityProperties();
        bombProps.setMaxCompressionRatio(5.0);
        SafeZipExtractor bombGuard = new SafeZipExtractor(bombProps);
        // Highly compressible repeated text exceeds 5:1 ratio easily.
        Path bombZip = writeZip(Map.of("big.ts", "A".repeat(50_000)));
        ArchiveSecurityException bombEx = assertThrows(
                ArchiveSecurityException.class,
                () -> bombGuard.validateAndExtract(bombZip, tempDir.resolve("bomb"))
        );
        assertEquals("ZIP_BOMB_DETECTED", bombEx.getErrorCode());
    }

    private Path writeZip(Map<String, String> files) throws IOException {
        Path zip = tempDir.resolve("archive-" + System.nanoTime() + ".zip");
        try (ZipArchiveOutputStream zos = new ZipArchiveOutputStream(zip)) {
            for (Map.Entry<String, String> entry : files.entrySet()) {
                ZipArchiveEntry ze = new ZipArchiveEntry(entry.getKey());
                zos.putArchiveEntry(ze);
                zos.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeArchiveEntry();
            }
        }
        return zip;
    }

    private Path writeRawEntry(String name, String content) throws IOException {
        Path zip = tempDir.resolve("raw-" + System.nanoTime() + ".zip");
        try (ZipArchiveOutputStream zos = new ZipArchiveOutputStream(zip)) {
            ZipArchiveEntry ze = new ZipArchiveEntry(name);
            zos.putArchiveEntry(ze);
            zos.write(content.getBytes(StandardCharsets.UTF_8));
            zos.closeArchiveEntry();
        }
        return zip;
    }
}
