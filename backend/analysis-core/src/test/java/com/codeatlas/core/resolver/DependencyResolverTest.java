package com.codeatlas.core.resolver;

import com.codeatlas.core.graph.DependencyKind;
import com.codeatlas.core.graph.ResolutionStatus;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DependencyResolverTest {

    @Test
    void resolvesRelativeExtensionsIndexFilesAndTsEsmSwaps() {
        Map<String, String> files = Map.of(
                "src/app.ts", "id-app",
                "src/utils/math.ts", "id-math",
                "src/ui/Button.tsx", "id-btn",
                "src/models/index.ts", "id-models",
                "src/esm/helper.ts", "id-esm"
        );
        DependencyResolver resolver = new DependencyResolver(files);

        ResolvedDependency relExt = resolver.resolve("id-app", "src/app.ts",
                new ParsedImport("./utils/math", DependencyKind.ES_NAMED, false, false, true, 1, 0));
        assertEquals(ResolutionStatus.RESOLVED, relExt.status());
        assertEquals("src/utils/math.ts", relExt.targetPath());
        assertEquals("./utils/math", relExt.originalSpecifier());

        ResolvedDependency tsx = resolver.resolve("id-app", "src/app.ts",
                new ParsedImport("./ui/Button", DependencyKind.ES_DEFAULT, false, false, true, 2, 0));
        assertEquals("src/ui/Button.tsx", tsx.targetPath());

        ResolvedDependency index = resolver.resolve("id-app", "src/app.ts",
                new ParsedImport("./models", DependencyKind.ES_NAMED, false, false, true, 3, 0));
        assertEquals("src/models/index.ts", index.targetPath());

        ResolvedDependency esmSwap = resolver.resolve("id-app", "src/app.ts",
                new ParsedImport("./esm/helper.js", DependencyKind.ES_NAMED, false, false, true, 4, 0));
        assertEquals("src/esm/helper.ts", esmSwap.targetPath());
    }

    @Test
    void parsesTsConfigJsoncWithCommentsAndResolvesAliases() {
        String tsconfig = """
                {
                  // Base directory for path aliases
                  "compilerOptions": {
                    "baseUrl": ".",
                    /* trailing comma allowed */
                    "paths": {
                      "@utils/*": ["src/utils/*"],
                      "@cfg": ["src/config.ts"],
                    }
                  }
                }
                """;
        TsConfigPaths paths = TsConfigPaths.parseJsonc(tsconfig);
        DependencyResolver resolver = new DependencyResolver(
                Map.of("src/utils/validator.ts", "v", "src/config.ts", "c"),
                paths
        );

        ResolvedDependency wildcard = resolver.resolve("x", "src/a.ts",
                new ParsedImport("@utils/validator", DependencyKind.ES_NAMED, false, false, true, 1, 0));
        assertEquals(ResolutionStatus.RESOLVED, wildcard.status());
        assertEquals("src/utils/validator.ts", wildcard.targetPath());

        ResolvedDependency exact = resolver.resolve("x", "src/a.ts",
                new ParsedImport("@cfg", DependencyKind.ES_DEFAULT, false, false, true, 2, 0));
        assertEquals(ResolutionStatus.RESOLVED, exact.status());
        assertEquals("src/config.ts", exact.targetPath());

        // Matching explicit alias prefix whose target is missing must report UNRESOLVED, not EXTERNAL.
        ResolvedDependency missingAlias = resolver.resolve("x", "src/a.ts",
                new ParsedImport("@utils/missing", DependencyKind.ES_NAMED, false, false, true, 3, 0));
        assertEquals(ResolutionStatus.UNRESOLVED, missingAlias.status());
        assertNull(missingAlias.targetFileId());
    }

    @Test
    void classifiesExternalUnresolvedRootEscapeAndDynamicImports() {
        DependencyResolver resolver = new DependencyResolver(Map.of("src/a.ts", "a"));

        ResolvedDependency pkg = resolver.resolve("a", "src/a.ts",
                new ParsedImport("express", DependencyKind.ES_DEFAULT, false, false, true, 1, 0));
        assertEquals(ResolutionStatus.EXTERNAL, pkg.status());

        ResolvedDependency scopedPkg = resolver.resolve("a", "src/a.ts",
                new ParsedImport("@tanstack/react-query", DependencyKind.ES_NAMED, false, false, true, 2, 0));
        assertEquals(ResolutionStatus.EXTERNAL, scopedPkg.status());

        ResolvedDependency nodeBuiltin = resolver.resolve("a", "src/a.ts",
                new ParsedImport("node:path", DependencyKind.ES_NAMESPACE, false, false, true, 3, 0));
        assertEquals(ResolutionStatus.EXTERNAL, nodeBuiltin.status());

        ResolvedDependency missingRel = resolver.resolve("a", "src/a.ts",
                new ParsedImport("./nope", DependencyKind.ES_NAMED, false, false, true, 4, 0));
        assertEquals(ResolutionStatus.UNRESOLVED, missingRel.status());

        ResolvedDependency escapeRoot = resolver.resolve("a", "src/a.ts",
                new ParsedImport("../../../outside", DependencyKind.ES_NAMED, false, false, true, 5, 0));
        assertEquals(ResolutionStatus.UNRESOLVED, escapeRoot.status());

        ResolvedDependency dynamicComputed = resolver.resolve("a", "src/a.ts",
                new ParsedImport(null, DependencyKind.DYNAMIC_COMPUTED, false, true, false, 6, 0));
        assertEquals(ResolutionStatus.UNSUPPORTED_DYNAMIC, dynamicComputed.status());
    }

    @Test
    void graphBuilderAggregatesCountsIssuesAndParallelEdges() {
        ParsedFileResult a = new ParsedFileResult(
                "src/a.ts",
                ParseStatus.PARSED,
                10,
                120,
                "hash-a",
                List.of(),
                List.of(
                        new ParsedImport("./b", DependencyKind.ES_NAMED, false, false, true, 1, 0),
                        new ParsedImport("./b", DependencyKind.ES_TYPE_ONLY, true, false, true, 2, 0),
                        new ParsedImport("lodash", DependencyKind.ES_DEFAULT, false, false, true, 3, 0),
                        new ParsedImport("./missing", DependencyKind.ES_NAMED, false, false, true, 4, 0),
                        new ParsedImport(null, DependencyKind.DYNAMIC_COMPUTED, false, true, false, 5, 0)
                ),
                List.of()
        );
        ParsedFileResult b = new ParsedFileResult(
                "src/b.ts", ParseStatus.PARSED, 5, 60, "hash-b", List.of(), List.of(), List.of()
        );

        GraphAssemblyResult assembly = GraphBuilder.build(List.of(a, b), TsConfigPaths.empty());
        assertEquals(2, assembly.graph().nodeCount());
        assertEquals(1, assembly.graph().edgeCount());
        assertEquals(2, assembly.graph().statementCount());
        assertEquals(2, assembly.resolvedCount());
        assertEquals(1, assembly.externalCount());
        assertEquals(1, assembly.unresolvedCount());
        assertEquals(1, assembly.unsupportedDynamicCount());
        assertFalse(assembly.allIssues().isEmpty());
        assertTrue(assembly.allIssues().stream().anyMatch(i -> "UNRESOLVED_IMPORT".equals(i.type())));
    }
}
