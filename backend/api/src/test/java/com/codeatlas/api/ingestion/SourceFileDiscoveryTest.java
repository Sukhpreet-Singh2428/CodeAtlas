package com.codeatlas.api.ingestion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceFileDiscoveryTest {

    @TempDir
    Path tempDir;

    @Test
    void unwrapsSingleTopLevelFolderFiltersIgnoresAndComputesSha256() throws IOException {
        Path wrapper = tempDir.resolve("my-repo-main");
        Files.createDirectories(wrapper.resolve("src"));
        Files.createDirectories(wrapper.resolve("node_modules/pkg"));
        Files.createDirectories(wrapper.resolve("dist"));
        Files.createDirectories(wrapper.resolve(".git"));

        Files.writeString(wrapper.resolve("tsconfig.json"), "{\"compilerOptions\":{}}");
        Files.writeString(wrapper.resolve("src/app.ts"), "export const a = 1;\n");
        Files.writeString(wrapper.resolve("src/app.test.ts"), "test('x', () => {});\n");
        Files.writeString(wrapper.resolve("src/types.d.ts"), "declare module 'x';\n");
        Files.writeString(wrapper.resolve("node_modules/pkg/index.js"), "module.exports = {};\n");
        Files.writeString(wrapper.resolve("dist/app.js"), "exports.a = 1;\n");
        Files.writeString(wrapper.resolve(".git/HEAD"), "ref: refs/heads/main\n");

        SourceFileDiscovery discovery = new SourceFileDiscovery(new ArchiveSecurityProperties());
        SourceFileDiscovery.DiscoveryResult result = discovery.discover(
                tempDir,
                Set.of(),
                List.of("*.test.ts", "*.d.ts"),
                Set.of()
        );

        assertEquals(wrapper, result.projectRoot());
        assertTrue(result.tsConfigPath().isPresent());
        assertEquals(1, result.sourceFiles().size());
        DiscoveredSourceFile app = result.sourceFiles().get(0);
        assertEquals("src/app.ts", app.relativePath());
        assertEquals(".ts", app.extension());
        assertEquals(64, app.contentHash().length());
        assertTrue(app.sizeBytes() > 0);
    }

    @Test
    void rejectsArchiveWithZeroSupportedSourceFiles() throws IOException {
        Files.writeString(tempDir.resolve("README.md"), "# docs only");
        SourceFileDiscovery discovery = new SourceFileDiscovery(new ArchiveSecurityProperties());

        ArchiveSecurityException ex = assertThrows(
                ArchiveSecurityException.class,
                () -> discovery.discover(tempDir, Set.of(), List.of(), Set.of())
        );
        assertEquals("NO_SOURCE_FILES", ex.getErrorCode());
    }

    @Test
    void enforcesMaxSourceFileLimit() throws IOException {
        Files.writeString(tempDir.resolve("a.ts"), "export const a = 1;");
        Files.writeString(tempDir.resolve("b.ts"), "export const b = 2;");
        ArchiveSecurityProperties props = new ArchiveSecurityProperties();
        props.setMaxSourceFiles(1);

        SourceFileDiscovery discovery = new SourceFileDiscovery(props);
        ArchiveSecurityException ex = assertThrows(
                ArchiveSecurityException.class,
                () -> discovery.discover(tempDir, Set.of(), List.of(), Set.of())
        );
        assertEquals("TOO_MANY_SOURCE_FILES", ex.getErrorCode());
    }
}
