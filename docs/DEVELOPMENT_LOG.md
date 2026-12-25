# CodeAtlas — Development Log

## Chunk 0 — Repository Audit and Complete Engineering Plan
- Audited existing repository (`main`, `origin`, `stitch_codeatlas_product_system/` with 11 screens + design system doc).
- Identified local runtimes: Oracle JDK 21.0.6 (`JAVA_HOME` unset), Node.js v22.18.0, npm 10.9.3 (`pnpm` absent), PostgreSQL 18.4 (not on `PATH`), Git 2.47.1, Docker absent.
- Authored `PROJECT_PLAN.md`, `DECISIONS.md`, `TASK_LOG.md`, `docs/ARCHITECTURE.md`, `docs/API_CONTRACT.md`, `docs/DATABASE_SCHEMA.md`, `docs/ALGORITHMS.md`.

## Chunk 1 — Project Foundation and Repository Structure
- Copied approved planning documentation into the repository and added `.gitignore`, `.env.example`, and `DESIGN.md`.
- Scaffolded Maven multi-module backend (`backend/pom.xml`, `backend/analysis-core`, `backend/api` with Spring Boot 3.4.3 and Actuator `/actuator/health`).
- Scaffolded `parser-service/` (Node.js + TypeScript) and `frontend/` (React + TypeScript + Vite + Tailwind CSS configured with Stitch design tokens).
- Committed locally as `10cb55f` and pushed to `origin/main` upon explicit user approval.

## Chunk 2 — Java Graph Core (`backend/analysis-core`)
- Implemented immutable `DependencyGraph` backed by dual `LinkedHashSet` adjacency lists (`forwardAdj`, `reverseAdj`) plus parallel-edge metadata (`edgeMetadata`).
- Implemented iterative (stack-safe) graph algorithms with zero Spring or third-party graph-library dependencies:
  - `BfsTraversal` & `BfsResult` (forward/reverse, depth-bounded, shortest paths)
  - `DfsTraversal` & `DfsResult` (pre/post-order, disconnected components)
  - `CycleDetector` (3-color DFS detecting self-loops, 2-cycles, long cycles, deduplicated signatures)
  - `TarjanSccFinder` (single-pass iterative Tarjan's SCC, self-loops treated as cyclic, cycle edge marking, representative cycle paths)
  - `TopologicalSorter` (iterative Kahn's algorithm in `DEPENDENCY_FIRST` order, explicit unavailable state with blocked nodes when cyclic)
  - `ImpactAnalyzer` (reverse-graph BFS separating direct vs transitive dependents, shortest import-direction paths, graph-derived metrics)
- Added JUnit 5 tests covering empty, single-node, single-edge, parallel-edge, diamond DAG, unequal-path, self-loop, multi-SCC bridge, cyclic impact, and 5,000-node synthetic stress scenarios.
- Committed locally as `205a8a0` and pushed to `origin/main`.

## Chunk 3 — JavaScript/TypeScript Parser Component (`parser-service`)
- Added `@babel/parser` (zero `@babel/traverse` bloat; custom iterative AST walker).
- Implemented `src/types.ts` (schema v1.0 contract), `src/astParser.ts` (plugin selection across all 8 JS/TS extensions), `src/extractor.ts` (ES imports, re-exports including `export * as ns`, static & computed dynamic imports, static & computed CommonJS `require()`, exports, line/column metadata, recoverable syntax errors), and `src/cli.ts` (`stdin`/`stdout` batch JSON CLI).
- Fixed `package.json` `main` entrypoint to `dist/src/cli.js` and handled Babel's `ExportNamespaceSpecifier` AST representation for `export * as ns from`.
- Verified with `node:test` (`7/7` passing, including end-to-end CLI subprocess invocation). Zero graph logic inside `parser-service`.
- Committed locally as `b6154e7` and pushed to `origin/main`.

## Chunk 4 — Java Dependency Resolver and Graph Integration
- Added `sample-projects/commerce-platform-mini/` (13 `.ts` files + `tsconfig.json` exercising 2 circular SCCs, `@utils/*` path alias, `index.ts` barrel re-export, parallel type-only import, `express` external import, unresolved relative import, static `require()`, and computed dynamic `import()`).
- Implemented pure Java `com.codeatlas.core.resolver`: `ParseStatus`, `ParsedImport`, `ParsedExport`, `ParsedIssue`, `ParsedFileResult`, `TsConfigPaths` (JSONC comment-stripping parser for `baseUrl`/`paths`), `ResolvedDependency`, `DependencyResolver` (relative, alias, extension fallback, TS `.js`→`.ts` ESM swaps, `index.*`, external, unresolved, dynamic), `GraphAssemblyResult`, and `GraphBuilder`.
- Implemented `com.codeatlas.api.parser`: `ParserFileInput`, `ParserClient` port, `ParserException`, and `SubprocessParserClient` (concurrent stdout/stderr readers to prevent pipe deadlocks, timeout with forced destroy, schema validation).
- Updated `.env.example` and `application.yml` `parser.script-path` default to `../parser-service/dist/src/cli.js`.
- Verified end-to-end (`ParserToGraphIntegrationTest` executing real `parser-service` CLI → resolver → graph → Tarjan SCC → Kahn topo → ImpactAnalyzer in 228 ms; 25/25 backend tests passing).
- Committed locally as `2a81349` and pushed to `origin/main`.

## Chunk 5 — Database and Persistence Layer
- Added `spring-boot-starter-data-jpa`, `org.postgresql:postgresql`, `flyway-core`, and `flyway-database-postgresql` to `backend/api/pom.xml`.
- Authored `V1__initial_schema.sql` with all 8 tables (`projects`, `analyses`, `analysis_stage_events`, `scc_groups`, `source_files`, `dependencies`, `analysis_issues`, `workspace_settings`), `JSONB` columns, case-insensitive unique project name index, `CHECK` constraints, partial indexes, cascade deletes, and singleton settings seed row.
- Implemented JPA entities, domain enums, 8 Spring Data repositories, and `SnapshotPersistenceService` (atomic snapshot commit + `REQUIRES_NEW` stage progress updates).
- Confirmed `postgresql-x64-18` service is running on `127.0.0.1:5432`; `PostgresPersistenceIntegrationTest` is gated on `DB_PASSWORD` because local DB credentials are not yet configured in environment or `.env`.
- Converted `HealthControllerTest` to `@WebMvcTest` so HTTP slice tests run independently of live DB credentials.
- Verified with `mvn.cmd test`: 22/22 `analysis-core` passed, 3/3 active `api` tests passed, 1 live-DB test skipped awaiting `DB_PASSWORD`.
- Committed locally as `52b1c3d` and pushed to `origin/main`.

## Chunk 6 — Secure Project Upload and Analysis Pipeline
- Added Apache Commons Compress `1.27.1` to `backend/api/pom.xml` for reliable central-directory ZIP inspection and POSIX symlink detection.
- Implemented `com.codeatlas.api.ingestion`: `ArchiveSecurityException`, `ArchiveSecurityProperties`, `TempWorkspaceManager` (isolated UUID dirs, non-symlink recursive deletion, orphan sweep), `SafeZipExtractor` (magic bytes, size/entry/compression-ratio ZIP-bomb guards, canonical-path ZIP Slip rejection, absolute/drive/null-byte checks, POSIX symlink rejection), `DiscoveredSourceFile`, and `SourceFileDiscovery` (single-wrapper-dir unwrap, ignore dirs + globs, SHA-256, `tsconfig.json` detection, max-file & zero-file guards).
- Implemented `com.codeatlas.api.pipeline`: `AsyncConfig` (bounded `ThreadPoolTaskExecutor` + scheduled orphan sweep), `AnalysisJobRequest`, `AnalysisPipelineService` (all 8 persisted stages, `afterCommit` async dispatch, metadata merge, error recovery, guaranteed `finally` cleanup), and `SampleProjectService` (packages `commerce-platform-mini/` through the real pipeline).
- Verified with `mvn.cmd test`: 22/22 `analysis-core`, 12/12 active `api` tests passing (including 8-stage end-to-end run completing in 287 ms with verified temp cleanup), 1 live-DB test skipped awaiting `DB_PASSWORD`.
- Committed locally as `3685061` and pushed to `origin/main`.

## Chunk 7 — Backend Analysis APIs (`/api/v1`)
- Added `springdoc-openapi-starter-webmvc-ui:2.8.5` (OpenAPI 3 / Swagger UI), `WebConfig` (CORS), and `OpenApiConfig`.
- Added centralized exception handling (`GlobalExceptionHandler`, `ApiErrorResponse`, `ApiException` hierarchy) mapping validation, security, upload size, queue saturation (`429`), conflict (`409`), not-found (`404`), and unexpected errors consistently.
- Added clean DTO records (`PageResponse`, `ProjectDtos`, `AnalysisDtos`, `FileDtos`, `GraphDtos`) — no JPA entities exposed over HTTP.
- Implemented `WorkspaceService`, `ProjectService`, `AnalysisService`, and `AnalysisQueryService` (reconstructing pure-Java `DependencyGraph` from persisted snapshots for on-demand `ImpactAnalyzer`, `TopologicalSorter`, and `BfsTraversal` focus subgraphs).
- Implemented 5 REST controllers (`WorkspaceController`, `ProjectController`, `AnalysisController`, `FileController`, `GraphController`) covering the full `/api/v1` contract.
- Enabled `<parameters>true</parameters>` on `maven-compiler-plugin` in `backend/pom.xml` (required by Spring Boot 3.4 / Spring 6 when importing `spring-boot-dependencies` instead of inheriting `spring-boot-starter-parent`).
- Verified with `mvn.cmd clean test`: 22/22 `analysis-core`, 19/19 active `api` tests passing (41/41 executed), 1 live-DB test skipped awaiting `DB_PASSWORD`.
