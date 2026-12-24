package com.codeatlas.api.parser;

import com.codeatlas.core.algorithm.ImpactAnalysisResult;
import com.codeatlas.core.algorithm.ImpactAnalyzer;
import com.codeatlas.core.algorithm.SccResult;
import com.codeatlas.core.algorithm.TarjanSccFinder;
import com.codeatlas.core.algorithm.TopologicalOrderResult;
import com.codeatlas.core.algorithm.TopologicalSorter;
import com.codeatlas.core.graph.ResolutionStatus;
import com.codeatlas.core.resolver.GraphAssemblyResult;
import com.codeatlas.core.resolver.GraphBuilder;
import com.codeatlas.core.resolver.ParsedFileResult;
import com.codeatlas.core.resolver.TsConfigPaths;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end integration test executing the real parser-service CLI against
 * sample-projects/commerce-platform-mini and verifying resolution, graph construction,
 * Tarjan SCC detection, topological sorting, and reverse-graph impact analysis.
 */
class ParserToGraphIntegrationTest {

    @Test
    void parsesResolvesBuildsAndAnalyzesCommercePlatformMini() throws IOException {
        Path repoRoot = locateRepoRoot();
        Path sampleDir = repoRoot.resolve("sample-projects/commerce-platform-mini");
        Path scriptPath = repoRoot.resolve("parser-service/dist/src/cli.js");

        assertTrue(Files.isDirectory(sampleDir), "Missing sample fixture directory: " + sampleDir);
        assertTrue(Files.exists(scriptPath), "Missing built parser script: " + scriptPath);

        List<ParserFileInput> inputs;
        try (Stream<Path> walk = Files.walk(sampleDir)) {
            inputs = walk
                    .filter(Files::isRegularFile)
                    .filter(p -> p.toString().endsWith(".ts"))
                    .sorted(Comparator.comparing(Path::toString))
                    .map(p -> new ParserFileInput(
                            sampleDir.relativize(p).toString().replace('\\', '/'),
                            p,
                            ".ts"
                    ))
                    .toList();
        }
        assertEquals(13, inputs.size());

        SubprocessParserClient client = new SubprocessParserClient(
                new ObjectMapper(),
                "node",
                scriptPath.toString(),
                30
        );
        List<ParsedFileResult> parsed = client.parseFiles(inputs);
        assertEquals(13, parsed.size());

        TsConfigPaths tsConfig = TsConfigPaths.parseJsonc(Files.readString(sampleDir.resolve("tsconfig.json")));
        GraphAssemblyResult assembly = GraphBuilder.build(parsed, tsConfig);

        // 1. Verify resolution classifications
        assertEquals(13, assembly.graph().nodeCount());
        assertEquals(1, assembly.externalCount()); // express
        assertEquals(1, assembly.unresolvedCount()); // ../missing/deletedModule
        assertEquals(1, assembly.unsupportedDynamicCount()); // import(loaderName)

        assertTrue(assembly.allDependencies().stream()
                .anyMatch(d -> d.originalSpecifier().equals("express") && d.status() == ResolutionStatus.EXTERNAL));
        assertTrue(assembly.allDependencies().stream()
                .anyMatch(d -> d.originalSpecifier().equals("../missing/deletedModule") && d.status() == ResolutionStatus.UNRESOLVED));
        assertTrue(assembly.allDependencies().stream()
                .anyMatch(d -> d.originalSpecifier().equals("@utils/validator")
                        && d.status() == ResolutionStatus.RESOLVED
                        && "src/utils/validator.ts".equals(d.targetPath())));
        assertTrue(assembly.allDependencies().stream()
                .anyMatch(d -> d.originalSpecifier().equals("../models")
                        && d.status() == ResolutionStatus.RESOLVED
                        && "src/models/index.ts".equals(d.targetPath())));
        assertTrue(assembly.allDependencies().stream()
                .anyMatch(d -> d.status() == ResolutionStatus.UNSUPPORTED_DYNAMIC));

        // 2. Verify Tarjan SCC detects the 2 intended circular dependency groups
        SccResult scc = TarjanSccFinder.findStronglyConnectedComponents(assembly.graph());
        assertEquals(2, scc.cyclicComponents().size());
        assertEquals(4, scc.filesInCyclesCount());
        assertTrue(scc.isNodeInCycle("src/services/userService.ts"));
        assertTrue(scc.isNodeInCycle("src/services/orderService.ts"));
        assertTrue(scc.isNodeInCycle("src/middleware/authMiddleware.ts"));
        assertTrue(scc.isNodeInCycle("src/middleware/sessionService.ts"));
        assertFalse(scc.isNodeInCycle("src/utils/validator.ts"));

        // 3. Verify topological sort is unavailable due to cycles
        TopologicalOrderResult topo = TopologicalSorter.sort(assembly.graph());
        assertFalse(topo.available());
        assertFalse(topo.acyclic());
        assertTrue(topo.reason().contains("2 cyclic"));

        // 4. Verify reverse-graph impact analysis on src/utils/validator.ts
        ImpactAnalysisResult impact = ImpactAnalyzer.analyze(assembly.graph(), "src/utils/validator.ts");
        assertEquals(5, impact.directDependentCount()); // userService, orderService, userController, authMiddleware, legacyParser
        assertTrue(impact.transitiveDependents().stream()
                .anyMatch(f -> f.nodeId().equals("src/app.ts")));
    }

    private static Path locateRepoRoot() {
        Path cursor = Path.of("").toAbsolutePath().normalize();
        while (cursor != null) {
            if (Files.isDirectory(cursor.resolve("sample-projects")) && Files.isDirectory(cursor.resolve("parser-service"))) {
                return cursor;
            }
            cursor = cursor.getParent();
        }
        throw new IllegalStateException("Could not locate CodeAtlas repository root from " + Path.of("").toAbsolutePath());
    }
}
