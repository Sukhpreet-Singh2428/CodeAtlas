# CodeAtlas — Master Project Plan

> **Document Status:** Chunk 0 Deliverable (Planning Only — awaiting user approval before Chunk 1)
> **Repository:** `https://github.com/Sukhpreet-Singh2428/CodeAtlas.git` (`main`)
> **Local Workspace:** `d:\CodeAtlas`

---

## 1. Executive Summary

**CodeAtlas** is a Codebase Intelligence & Dependency Impact Analyzer for JavaScript and TypeScript projects. Developers upload a project ZIP archive, CodeAtlas parses source files statically using an isolated Babel AST adapter (`@babel/parser`), resolves module imports in Java, constructs a directed dependency graph with a **custom pure-Java graph engine**, executes graph algorithms (BFS, DFS, 3-color cycle detection, Kahn's topological sort, Tarjan's SCC, and reverse-graph BFS impact analysis), persists immutable analysis snapshots in PostgreSQL, and visualizes results in a React + TypeScript + React Flow UI faithful to the supplied Stitch design system.

---

## 2. Chunk 0 Repository & Environment Audit

### 2.1 Git & Existing Files
| Item | Finding |
|---|---|
| Current branch | `main` (tracking `origin/main`, up to date) |
| Remote | `origin` → `https://github.com/Sukhpreet-Singh2428/CodeAtlas.git` |
| Working tree | Clean (no uncommitted user changes) |
| Existing commits | `a443e0c` (Initial commit), `11ec14f` (`codeatlas : UI/UX design and references!`) |
| Root files | `README.md` (11 bytes: `# CodeAtlas`) |
| Design assets | `stitch_codeatlas_product_system/` containing `codeatlas_design_system.md` (301 lines) and 11 screen folders (`01_welcome` … `11_settings`), each with `code.html` and `screen.png` |
| Missing expected assets | No root `DESIGN.md` (design system lives at `stitch_codeatlas_product_system/codeatlas_design_system.md`) and no `components/` sticker sheet directory |

### 2.2 Installed Toolchains & Environment Notes
| Tool | Status | Version / Path | Action Needed |
|---|---|---|---|
| Java (JDK) | Available | Oracle JDK `21.0.6 LTS` (`C:\Program Files\Java\jdk-21\bin`) | Set `JAVA_HOME=C:\Program Files\Java\jdk-21` in local shell / scripts |
| `javac` | Available | `21.0.6` | Ready |
| Maven (`mvn`) | Installed, **not on PATH** | `C:\tools\apache-maven-3.9.6` (**Access Denied** in sandbox) and IntelliJ IDEA 2026.1.3 bundled Maven 3 | Ship Maven Wrapper (`mvnw`/`mvnw.cmd`) in `backend/` in Chunk 1; verify user-shell permissions for `C:\tools\apache-maven-3.9.6` |
| Node.js | Available | `v22.18.0` (`C:\Program Files\nodejs\node.exe`) | Ready (includes built-in `node:test` runner) |
| npm | Available | `10.9.3` | Use `npm` as package manager (`pnpm` is not installed) |
| pnpm | Not installed | — | Do not require `pnpm` |
| PostgreSQL | Installed, **not on PATH** | `18.4` (`C:\Program Files\PostgreSQL\18\bin\psql.exe`) | Verify Windows service status & local credentials before Chunk 5 |
| Docker | Not installed | — | Provide `docker-compose.yml` for portability in Chunk 12; local dev uses native PostgreSQL 18 |
| Git | Available | `2.47.1.windows.2` | Ready |
| Python | Available | `3.12` | Available if needed for helper scripts |

> **Important Note on Chunk 0 Working Tree:** To honor both *"do not modify project files during this chunk"* and *"prepare the planning documents"*, these seven planning documents have been generated as reviewable artifacts in this session without modifying `d:\CodeAtlas`. Upon your approval, they will be committed into the repository root and `docs/` at the start of Chunk 1 (or earlier if you request).

---

## 3. Scope Boundaries

### In Scope (v1.0)
- Single-user local workspace (no login/JWT/multi-tenancy).
- Project management and ZIP archive upload (max 50 MB default, configurable).
- Static parsing of `.js`, `.jsx`, `.mjs`, `.cjs`, `.ts`, `.tsx`, `.mts`, `.cts` via `@babel/parser`.
- Java dependency resolution (relative paths, extension fallbacks, `index.*` resolution, basic `tsconfig.json` `compilerOptions.paths` & `baseUrl` aliases where present, external vs internal vs unresolved classification).
- Custom Java 21 graph engine (`analysis-core`, zero external graph libraries, zero Spring dependencies).
- Immutable analysis snapshots persisted in PostgreSQL 18 with Flyway migrations.
- Bounded async execution (`ThreadPoolTaskExecutor`) with 8 persisted progress stages.
- REST API under `/api/v1` with OpenAPI/Swagger documentation.
- React + TypeScript + Vite + Tailwind + React Flow UI faithful to `stitch_codeatlas_product_system/`.
- Workspace settings persisted for theme polarity (client) and default exclusion rules/extensions (server).
- A real bundled sample TypeScript project fixture analyzed through the actual pipeline to power "Explore sample project" cleanly (no fake hardcoded graph data).

### Explicitly Out of Scope (v1.0)
- GitHub OAuth or private repository cloning.
- Authentication / RBAC / multi-user workspaces.
- Executing uploaded code (`npm install`, builds, runtime instrumentation).
- Snapshot diffing between two historical runs (shown as "Planned" in Stitch screen `10_analysis_history`).
- Computed dynamic imports (`import(variable)`), runtime-generated requires, or complex monorepo/bundler plugins (reported as partial/unresolved warnings).
- Redis, Kafka, Elasticsearch, Kubernetes, or microservices.

---

## 4. Planned Repository Structure

```text
CodeAtlas/
├── backend/
│   ├── pom.xml                       # Parent aggregator POM (Java 21, Spring Boot 3.4.x pinned)
│   ├── mvnw / mvnw.cmd / .mvn/       # Maven Wrapper for reproducible builds
│   ├── analysis-core/                # Pure Java graph data structures, algorithms & resolver (NO Spring)
│   │   └── src/
│   │       ├── main/java/com/codeatlas/core/
│   │       └── test/java/com/codeatlas/core/
│   └── api/                          # Spring Boot REST API, persistence, ingestion & orchestration
│       └── src/
│           ├── main/java/com/codeatlas/api/
│           ├── main/resources/db/migration/
│           └── test/java/com/codeatlas/api/
├── parser-service/                   # Isolated Node.js + TypeScript @babel/parser batch CLI adapter
│   ├── src/
│   ├── tests/
│   ├── package.json
│   └── tsconfig.json
├── frontend/                         # React + TypeScript + Vite + Tailwind + React Flow
│   ├── src/
│   │   ├── components/               # Reusable design-system primitives
│   │   ├── features/                 # Domain-grouped components/hooks
│   │   ├── layouts/                  # WorkspaceShell, Header, Sidebar
│   │   ├── pages/                    # Route pages mapped 1:1 to Stitch screens
│   │   ├── hooks/
│   │   ├── services/                 # Typed API client & TanStack Query hooks
│   │   ├── types/
│   │   └── utils/
│   ├── package.json
│   └── vite.config.ts
├── sample-projects/
│   └── commerce-platform-mini/       # Small real TS project fixture (with intentional cycles & dynamic import)
├── docs/
│   ├── ARCHITECTURE.md
│   ├── API_CONTRACT.md
│   ├── ALGORITHMS.md
│   ├── DATABASE_SCHEMA.md
│   └── DEVELOPMENT_LOG.md
├── stitch_codeatlas_product_system/  # Preserved untouched as visual reference
├── PROJECT_PLAN.md
├── DECISIONS.md
├── TASK_LOG.md
├── .env.example
├── .gitignore
├── docker-compose.yml
└── README.md
```

---

## 5. Development Chunks & Definitions of Done

Each chunk ends with tests, build check, diff review, documentation update, local conventional Git commit (never pushed without explicit permission), structured report, and explicit approval gate.

| Chunk | Title | Key Deliverables | Definition of Done |
|---|---|---|---|
| **0** | Repository Audit & Complete Engineering Plan | Audit findings + 7 planning docs | Plan reviewed & approved by user; no repo code modified |
| **1** | Project Foundation & Repository Structure | Place planning docs + `DESIGN.md` link; `.gitignore`, `.env.example`; Maven multi-module (`analysis-core`, `api`) + wrapper; `parser-service` TS scaffold; `frontend` Vite+Tailwind scaffold; `/api/v1/health` (Actuator); dev scripts | Every module compiles/builds cleanly; smoke tests pass; local commit |
| **2** | Java Graph Core (`analysis-core`) | `FileNode`, `DependencyEdge`, `DependencyGraph` (forward & reverse adjacency lists), `BfsTraversal`, `DfsTraversal`, `CycleDetector` (3-color DFS), `TopologicalSorter` (Kahn's), `TarjanSccFinder`, `ImpactAnalyzer` (reverse BFS + shortest paths) | Full JUnit 5 suite covering empty, single-node, disconnected, diamond, multi-path, self-loop, 2-cycle, long-cycle, multi-SCC, acyclic, and large synthetic (5k+ nodes) graphs; complexity verified & documented |
| **3** | JS/TS Parser Component (`parser-service`) | TypeScript `@babel/parser` batch CLI reading JSON from stdin and writing normalized JSON to stdout; extracts ES imports (named/default/namespace/type-only/side-effect), re-exports (`export ... from`, `export * from`), static `import('...')`, static `require('...')`, exports, computed dynamic-import warnings, line/col, syntax errors | `node:test` suite passes for all 8 extensions, JSX/TSX, edge cases, and malformed syntax; zero graph logic inside parser |
| **4** | Java Dependency Resolver & Graph Integration | `ParserClient` interface + `SubprocessParserClient`; `DependencyResolver` (relative path normalization, extension fallback, `index.*`, basic `tsconfig.json` paths/baseUrl, external vs internal vs unresolved); `GraphBuilder` mapping resolved imports → `DependencyGraph` | Integration tests parse & build graphs for `sample-projects/commerce-platform-mini/` and verify exact nodes, edges, external imports, unresolved imports, and cycles |
| **5** | Database & Persistence Layer | PostgreSQL 18 config; Flyway `V1__initial_schema.sql`; JPA entities, Spring Data repositories, constraints, indexes, transactional boundaries, DTOs; workspace settings table | Migrations apply cleanly on PostgreSQL; repository/JPA tests pass (with Testcontainers or dedicated local test DB schema — verified without relying on H2 as final persistence) |
| **6** | Secure Project Upload & Analysis Pipeline | ZIP validation, ZIP Slip defense, ZIP bomb limits (file count, max uncompressed size, compression ratio), symlink rejection, ignore-pattern filtering, isolated temp dir + guaranteed cleanup, bounded `ThreadPoolTaskExecutor`, 8 persisted progress stages, error recovery | Security unit/integration tests reject traversal, symlinks, oversized/corrupt archives, non-ZIP files; end-to-end async pipeline completes and persists full snapshot |
| **7** | Backend Analysis APIs | Full `/api/v1` controllers (`projects`, `analyses`, `files`, `graph`, `impact`, `cycles`, `components`, `topological-order`, `settings`), pagination/filtering, Bean Validation, `@RestControllerAdvice` problem responses, OpenAPI/Swagger UI | MockMvc / Spring Boot integration tests verify status codes, payloads, pagination, filters, validation errors, and OpenAPI schema generation |
| **8** | Frontend Foundation & Workspace | Exact Stitch tokens (`Newsreader`, `Inter`, `JetBrains Mono`, warm ivory/charcoal, terracotta/sage, light/dark toggle), `WorkspaceShell`, routing, command palette (`⌘K`), Welcome (`01`), Dashboard (`02`), Create/Upload (`03`), Project Overview (`04`), Analysis Progress (`05`), Settings (`11`), TanStack Query + Zod/RHF | Faithful visual match to Stitch screens; real project creation, upload, polling progress, and settings persistence; Vitest + RTL tests pass |
| **9** | Dependency Graph Explorer & File Explorer | React Flow (`@xyflow/react`) Explorer (`06`) with custom nodes, directed edges (`A → B`), search/focus, filters (`All`, `Cycles`, `Unresolved`, folder), selection + right inspector panel, relationship highlighting, minimap, zoom/fit; File Explorer (`07`) with table, filters, file detail drawer | Driven 100% by real backend responses; keyboard accessible; responsive; loading/empty/error states tested |
| **10** | Impact Analysis & Cycle Explorer | Impact Analysis (`08`) with file picker, direct vs transitive buckets, distance hops, shortest-path explanations, "View in Graph"; Circular Dependencies (`09`) with Tarjan SCC cards, edge highlights, acyclic state, topological order view; Analysis History (`10`) | Verified directly against backend test fixtures and real snapshots; Vitest + RTL tests pass |
| **11** | Integration, Hardening & Final Quality | End-to-end Playwright flow (upload → analyze → graph → impact → cycles → history), security audit, accessibility (contrast/focus/keyboard), responsive check (1440/1280/768/390), synthetic large-project benchmark, dead-code removal | All suites pass; zero dead buttons or mocked backend features; honest measured latency numbers documented |
| **12** | Documentation, Local Deployment & Final Review | Final `README.md`, `docs/*` alignment, `docker-compose.yml`, clean-setup verification, interview walkthrough guide | Fresh setup verified from docs; final local commit; separate explicit ask before any GitHub push |

---

## 6. Risk Register

| Risk | Likelihood | Impact | Mitigation |
|---|---|---|---|
| Maven binary permission error (`C:\tools\apache-maven-3.9.6` Access Denied) & missing `JAVA_HOME` | High | Medium | Bundle Maven Wrapper (`mvnw`/`mvnw.cmd`) in `backend/`; document setting `JAVA_HOME`; verify build in Chunk 1 |
| PostgreSQL 18 service stopped or credentials unknown | Medium | Medium | Confirm service status & create local dev DB + `.env` before Chunk 5; never hardcode credentials |
| Docker unavailable locally | Confirmed | Low | Use native PostgreSQL 18 locally; still author valid `docker-compose.yml` for containerized runs |
| Large JS/TS codebases causing slow graph rendering in React Flow | Medium | High | Backend supports graph filtering (folder, cycles-only, unresolved-only, depth neighborhood around a focus node) & pagination; use Dagre/layered client layout with memoized custom nodes |
| Ambiguous `tsconfig.json` / monorepo aliases | Medium | Low | Implement clean best-effort `baseUrl` + `paths` resolution in Chunk 4; clearly surface unresolved aliases as warnings and document limitations |
| ZIP bomb / path traversal in uploads | Low | Critical | Strict streaming extraction with canonical path prefix check, max entries, max uncompressed bytes, max compression ratio, symlink skip, no code execution |
| Node subprocess hanging or crashing on malformed files | Medium | Medium | Per-batch process timeout, stderr capture, `@babel/parser` `errorRecovery: true` with structured per-file error entries |

---

## 7. Testing Strategy Summary

| Layer | Framework | Focus |
|---|---|---|
| `analysis-core` | JUnit 5 | Graph invariants, algorithm correctness, edge cases, reverse-edge semantics, 5k+ node stress test |
| `parser-service` | Node built-in `node:test` + `assert` | All 8 extensions, ES/CJS/dynamic/type-only/re-export syntax, line/column accuracy, malformed input & partial recovery |
| `api` (integration & security) | JUnit 5, Spring Boot Test, Mockito, MockMvc | ZIP security, resolver accuracy, Flyway migrations, transactions, async status transitions, REST contract |
| `frontend` | Vitest, React Testing Library, MSW (tests only) | Form validation, state transitions, graph filter logic, impact path rendering, error/empty states |
| End-to-End | Playwright | Real backend + parser + PostgreSQL + frontend flow on `commerce-platform-mini` |
