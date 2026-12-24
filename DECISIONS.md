# CodeAtlas — Architecture Decision Records (DECISIONS.md)

---

## ADR-001: Modular Monolith with Pure-Java Graph Engine
- **Decision:** Structure backend as a Maven multi-module project (`analysis-core` + `api`) in one Spring Boot process.
- **Why:** Keeps graph data structures and algorithms completely framework-independent, trivially testable, and crystal clear for code review/interviews without microservice overhead.
- **Alternatives Considered:** Single monolithic module (weaker boundary enforcement); microservices with Kafka/Redis (unnecessary complexity for v1 single-user scope).

## ADR-002: Parser Component as Batch Subprocess Adapter (`stdin`/`stdout` JSON)
- **Decision:** Implement `parser-service` as a Node.js + TypeScript CLI invoked once per analysis batch behind a Java `ParserClient` interface.
- **Why:** `@babel/parser` handles JS/JSX/TS/TSX/MJS/CJS/MTS/CTS cleanly. Running it as a single batch subprocess per analysis avoids per-file startup overhead, opens zero network ports, requires zero background daemons on native Windows dev, and guarantees strict isolation (syntax parsing only, no graph logic).
- **Alternatives Considered:** Persistent HTTP sidecar (slightly lower cold-start per batch, but adds port management, extra daemon, and SSRF/local-port surface); writing a JS/TS parser in Java (enormous effort and fragile edge-case support).

## ADR-003: Tarjan's Algorithm for Strongly Connected Components (Iterative)
- **Decision:** Use iterative Tarjan's SCC in `analysis-core`.
- **Why:** Single DFS pass in $O(V + E)$, matches Stitch screen `09_circular_dependencies` ("TARJAN SCC"), handles self-loops explicitly, and iterative execution eliminates JVM `StackOverflowError` risk on deep dependency chains.
- **Alternatives Considered:** Kosaraju's algorithm (two DFS passes + explicit transpose traversal; also $O(V + E)$), JGraphT library (explicitly forbidden — core engine must be custom Java).

## ADR-004: Kahn's Algorithm (`DEPENDENCY_FIRST`) for Topological Sort
- **Decision:** Use iterative Kahn's algorithm initialized on `outDegree == 0` (leaf modules with no internal dependencies come first).
- **Why:** Clearly detects cycles when emitted count `< V`, reports exact blocked vertices, and avoids recursion depth limits.
- **Alternatives Considered:** DFS post-order topological sort.

## ADR-005: `npm` + Maven Wrapper (`mvnw`) Over `pnpm` / Global Maven
- **Decision:** Use `npm` for `frontend/` and `parser-service/`, and ship Maven Wrapper (`mvnw`/`mvnw.cmd`) in `backend/`.
- **Why:** Chunk 0 audit confirmed `npm 10.9.3` is installed while `pnpm` is absent, and `mvn` is not on PATH (`C:\tools\apache-maven-3.9.6` returned Access Denied in sandbox).
- **Alternatives Considered:** Requiring global `pnpm`/`mvn` installs (breaks portability).

## ADR-006: PostgreSQL 18 + Flyway + Immutable Analysis Snapshots
- **Decision:** Persist all projects and immutable analysis snapshots in PostgreSQL with Flyway migrations; store metadata only (no full source file bodies).
- **Why:** Native PostgreSQL 18.4 is already installed locally; immutable snapshots keep history consistent and allow comparing/auditing past runs cleanly.
- **Alternatives Considered:** H2 in-memory DB (unsuitable as primary persistence); storing raw file contents (unnecessary storage & security footprint).

## ADR-007: Bounded In-Process Async Execution (`ThreadPoolTaskExecutor`)
- **Decision:** Execute analysis jobs asynchronously with a bounded thread pool (`core=2`, `max=4`, `queue=16`) and persist 8 pipeline progress stages in PostgreSQL.
- **Why:** Simple, deterministic, zero extra infrastructure (no Redis/RabbitMQ), and gives responsive UI progress polling.
- **Alternatives Considered:** Synchronous HTTP upload-and-wait (blocks HTTP threads, risks timeouts on larger projects); distributed job queue (over-engineered for v1).

## ADR-008: Exact Stitch Design System Implementation (No Generic Templates)
- **Decision:** Extract exact color tokens, typography (`Newsreader`, `Inter`, `JetBrains Mono`), spacing, radii, and editorial minimalist layout from `stitch_codeatlas_product_system/codeatlas_design_system.md` into Tailwind config + CSS variables supporting light & dark mode.
- **Why:** Ensures visual cohesion and faithful delivery of all 11 designed screens.

## ADR-009: Real Sample Fixture Instead of Hardcoded Mock Graphs
- **Decision:** Include a small real TypeScript sample repository (`sample-projects/commerce-platform-mini/`) analyzed through the real ingestion → parser → resolver → Java graph engine pipeline to power the "Explore sample project" button on the Welcome screen.
- **Why:** Guarantees zero fake graph data anywhere in the production user flow.

## ADR-010: Single-User Local Workspace Scope (No Auth in v1)
- **Decision:** Defer authentication, user accounts, and GitHub OAuth to post-v1.
- **Why:** Keeps engineering focus on the core Java graph engine, parsing accuracy, security hardening, and UI polish.
