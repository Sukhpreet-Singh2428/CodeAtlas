# CodeAtlas — System Architecture

> **Status:** Chunk 0 Design Specification

---

## 1. Architectural Style

CodeAtlas uses a **modular monolith** for the Java backend with one deliberately isolated syntax-parsing adapter (`parser-service`):

- **No microservices**, no Kafka, no Redis, no distributed task brokers.
- **`backend/analysis-core`** is pure Java 21 with zero framework dependencies so graph structures, dependency resolution logic, and algorithms are independently compilable, readable, and unit-testable.
- **`backend/api`** is a single Spring Boot 3.4.x application handling HTTP endpoints, security/ZIP ingestion, persistence (PostgreSQL + Flyway), async execution, and orchestration.
- **`parser-service`** is a tiny Node.js + TypeScript CLI powered by `@babel/parser` whose **sole responsibility** is turning JS/TS source files into normalized AST dependency facts JSON. It contains **zero** graph logic.
- **`frontend`** is a React + TypeScript + Vite SPA faithfully implementing the Stitch design system (`stitch_codeatlas_product_system/`).

---

## 2. Component Diagram

```mermaid
flowchart LR
    Browser["Frontend SPA<br/>React + TypeScript + React Flow"]
    subgraph Backend["Spring Boot Modular Monolith (Java 21)"]
        API["REST Controllers (/api/v1)<br/>+ Validation + OpenAPI"]
        SVC["Application Services<br/>Project, Analysis, Query, Settings"]
        ING["Secure Archive Ingestion<br/>ZipValidator + SafeExtractor"]
        PIPE["Bounded Async Pipeline<br/>ThreadPoolTaskExecutor"]
        RES["Dependency Resolver<br/>(analysis-core)"]
        CORE["Java Graph Engine<br/>BFS / DFS / Cycle / Topo / Tarjan SCC / Impact"]
        REPO["Spring Data JPA + Flyway"]
    end
    PARSER["parser-service<br/>Node.js + @babel/parser<br/>(stdin/stdout batch JSON)"]
    DB[("PostgreSQL 18")]
    TMP[("Isolated Temp Dir<br/>(deleted after run)")]

    Browser -->|"HTTP JSON / Multipart ZIP"| API
    API --> SVC
    SVC --> ING
    ING --> TMP
    SVC --> PIPE
    PIPE -->|"Batch JSON stdin"| PARSER
    PARSER -->|"AST facts JSON stdout"| PIPE
    PIPE --> RES
    RES --> CORE
    CORE --> SVC
    SVC --> REPO
    REPO --> DB
```

---

## 3. Dependency Direction Rules

Dependencies must flow strictly inward/downward:

```text
api.controller  -->  api.service  -->  api.repository  -->  PostgreSQL
                          |
                          +-->  api.ingestion (safe ZIP & file discovery)
                          +-->  api.parser (ParserClient port / SubprocessParserClient adapter)
                          +-->  analysis-core (pure Java graph & resolution engine)
```

- `analysis-core` MUST NOT import Spring, Jakarta Persistence, Jackson (keep model POJOs/records pure), or JGraphT.
- Controllers MUST NOT access repositories or `analysis-core` directly — always via services and DTOs.
- `parser-service` MUST NOT construct graphs, resolve imports to project files, or compute traversals/cycles/impact.

---

## 4. Parser Communication Strategy

**Chosen Design:** `ParserClient` interface in `backend/api` with **`SubprocessParserClient`** invoking `node parser-service/dist/cli.js` once **per analysis batch** over stdin/stdout JSON.

### Why this over an HTTP sidecar?
- Single batch invocation eliminates per-file process spawn overhead while avoiding running a second persistent HTTP server/port.
- Zero network attack surface and zero port conflicts on developer machines (especially Windows native dev without Docker).
- Clean lifecycle: Java enforces a configurable execution timeout (e.g., 120s), captures stderr for diagnostics, reads bounded stdout JSON, and destroys stuck processes cleanly.
- Easy to test deterministically with JSON fixtures.
- Because it sits behind the `ParserClient` interface, an `HttpParserClient` can be swapped in later if horizontal scaling is ever required.

### Batch JSON Contract (Java → Parser → Java)

**Request (stdin):**
```json
{
  "schemaVersion": "1.0",
  "files": [
    { "relativePath": "src/services/userService.ts", "absolutePath": "/tmp/codeatlas-<uuid>/src/services/userService.ts", "extension": ".ts" }
  ],
  "options": {
    "errorRecovery": true,
    "includeExports": true
  }
}
```
*(Passing `absolutePath` inside the isolated temp directory avoids loading huge source strings into Java heap just to serialize them.)*

**Response (stdout):**
```json
{
  "schemaVersion": "1.0",
  "results": [
    {
      "relativePath": "src/services/userService.ts",
      "parseStatus": "PARSED",
      "lineCount": 184,
      "exports": [
        { "name": "UserService", "kind": "NAMED", "line": 12, "column": 1 }
      ],
      "imports": [
        {
          "specifier": "../utils/validator",
          "kind": "ES_NAMED",
          "isTypeOnly": false,
          "isDynamic": false,
          "isStatic": true,
          "line": 2,
          "column": 0
        },
        {
          "specifier": null,
          "kind": "DYNAMIC_COMPUTED",
          "isTypeOnly": false,
          "isDynamic": true,
          "isStatic": false,
          "line": 44,
          "column": 12
        }
      ],
      "issues": [
        {
          "type": "COMPUTED_DYNAMIC_IMPORT",
          "severity": "WARNING",
          "line": 44,
          "column": 12,
          "message": "Dynamic import specifier is not a string literal and cannot be statically resolved."
        }
      ]
    }
  ]
}
```

`parseStatus`: `PARSED`, `PARSED_WITH_WARNINGS`, `FAILED`.
`kind` values: `ES_DEFAULT`, `ES_NAMED`, `ES_NAMESPACE`, `ES_SIDE_EFFECT`, `ES_TYPE_ONLY`, `RE_EXPORT_NAMED`, `RE_EXPORT_ALL`, `DYNAMIC_STATIC`, `DYNAMIC_COMPUTED`, `REQUIRE_STATIC`, `REQUIRE_COMPUTED`.

---

## 5. Analysis Pipeline (8 Persisted Progress Stages)

Directly aligned with Stitch screen `05_analysis_in_progress`:

| # | Enum (`progressStage`) | Responsibility |
|---|---|---|
| 1 | `ARCHIVE_VALIDATION` | Verify ZIP magic bytes/structure, file size, entry count, compression ratio |
| 2 | `SOURCE_DISCOVERY` | Safe extraction to temp UUID dir, apply ignore patterns, filter 8 JS/TS extensions, compute SHA-256 & byte size |
| 3 | `AST_PARSING` | Invoke `parser-service` batch CLI with `@babel/parser` |
| 4 | `DEPENDENCY_EXTRACTION` | Validate & normalize parser JSON facts, record parse warnings/errors & exports |
| 5 | `IMPORT_RESOLUTION` | Java `DependencyResolver` classifies `RESOLVED`, `EXTERNAL`, `UNRESOLVED`, `UNSUPPORTED_DYNAMIC` (with extension/index/`tsconfig` fallback) |
| 6 | `GRAPH_CONSTRUCTION` | Build directed `DependencyGraph` (`A → B` means `A` imports `B`) with forward & reverse adjacency lists |
| 7 | `GRAPH_ANALYSIS` | Run 3-color DFS cycle detection, Tarjan's SCC, Kahn's topological sort, fan-in/fan-out summary metrics |
| 8 | `REPORT_GENERATION` | Persist snapshot (`source_files`, `dependencies`, `analysis_issues`, summary counts & cached SCC metadata) in a single transaction; delete temp dir in `finally` |

**Terminal Job Statuses:** `COMPLETED`, `COMPLETED_WITH_WARNINGS`, `FAILED`.
**Active Job Statuses:** `QUEUED`, `RUNNING`.

### Concurrency Model
- Spring `ThreadPoolTaskExecutor` with bounded pool (default `core=2`, `max=4`, `queueCapacity=16`, configurable via `application.yml`).
- Rejection policy returns HTTP `429 Too Many Requests` / `503` with clear message if queue is saturated.
- Progress stage updates commit in short independent transactions (`REQUIRES_NEW`) so polling clients see real-time progress without holding a long write lock.
- Final snapshot data (source files, dependencies, issues, final counts, status) commits atomically so clients never observe half-persisted graphs.

---

## 6. Security Architecture (Archive Ingestion)

Every uploaded ZIP is treated as untrusted input:
1. **Format check:** Extension `.zip`, valid MIME hint, and actual ZIP central-directory/header validation via `ZipInputStream`/`ZipFile`.
2. **Configurable hard limits:**
   - Max compressed archive size: `50 MB` (matches Stitch screen `03_create_new_project`).
   - Max extracted total size: `250 MB` (ZIP bomb defense).
   - Max compression ratio per entry: `100:1`.
   - Max archive entry count: `10,000`.
   - Max supported source file count: `5,000`.
   - Max single source file size: `2 MB`.
3. **ZIP Slip defense:** Resolve each entry against `extractionRoot.toRealPath()` / `.normalize()` and reject if `!targetPath.startsWith(extractionRoot)`. Reject absolute paths, drive letters (`C:\`), null bytes, and `..` segments.
4. **Symlink defense:** Detect POSIX symlink mode bits via Apache Commons Compress `ZipArchiveEntry.isUnixSymlink()` (or skip entries with reparse/link flags) and reject/skip without following links.
5. **Exclusion filtering:** Ignore `node_modules/`, `.git/`, `dist/`, `build/`, `coverage/`, `vendor/`, `.next/`, `out/`, plus user-configured patterns from settings.
6. **Zero code execution:** Never invoke `npm`, `node` on uploaded files, Maven, or shell commands referencing uploaded paths. `parser-service` only parses text with `@babel/parser`.
7. **Temp cleanup policy:** Each run extracts to `<tempBase>/<analysisId>/` and deletes the directory recursively in a `finally` block. A startup/scheduled sweep removes any orphaned temp dirs older than 1 hour (in case of hard JVM crash).
8. **Data minimization:** Full source file contents are **never** stored in PostgreSQL — only normalized relative path, metadata, exports, dependency edges, and issues.

---

## 7. Frontend Architecture & Stitch Design Mapping

### Design Tokens
Source of truth: `stitch_codeatlas_product_system/codeatlas_design_system.md`
- **Fonts:** `Newsreader` (editorial titles), `Inter` (UI/body), `JetBrains Mono` (paths, symbols, metrics with `tabular-nums`).
- **Palette:** Warm ivory `#F7F6F2` / deep charcoal `#171714`, hairline borders `#E8E5DD` / `#34342E`, muted terracotta `#C8795B` / `#904C31` (primary, selected, dependents), muted sage `#879682` / `#546250` (direct dependencies, healthy).
- **Theme:** Light & Dark mode toggled via `class` strategy on `<html>`, persisted in `localStorage` + synced with Settings screen.
- **No gradients, no glassmorphism, no neon glows.** Crisp `1px` borders and tonal layering.

### Route & Stitch Screen Map
| Route | Stitch Reference | Primary Data Source |
|---|---|---|
| `/` (when no projects or explicit welcome link) | `01_welcome` | `GET /api/v1/projects` + sample project trigger |
| `/dashboard` | `02_main_dashboard` | `GET /api/v1/workspace/overview`, `GET /api/v1/projects` |
| `/projects` | (reuses Dashboard/list pattern) | `GET /api/v1/projects` |
| `/projects/new` | `03_create_new_project` | `POST /api/v1/projects`, `POST /api/v1/projects/{id}/analyses` |
| `/projects/:projectId` | `04_project_overview` | `GET /api/v1/projects/{id}`, `GET /api/v1/analyses/{analysisId}/summary` |
| `/projects/:projectId/analyses/:analysisId/progress` | `05_analysis_in_progress` | `GET /api/v1/analyses/{analysisId}` (polled every 1s while active) |
| `/projects/:projectId/analyses/:analysisId/graph` | `06_dependency_graph_explorer` | `GET /api/v1/analyses/{analysisId}/graph`, `/files/{fileId}` |
| `/projects/:projectId/analyses/:analysisId/files` | `07_file_explorer` | `GET /api/v1/analyses/{analysisId}/files`, `/files/{fileId}` |
| `/projects/:projectId/analyses/:analysisId/impact` | `08_impact_analysis` | `POST /api/v1/analyses/{analysisId}/impact` |
| `/projects/:projectId/analyses/:analysisId/cycles` | `09_circular_dependencies` | `GET /api/v1/analyses/{analysisId}/cycles`, `/components`, `/topological-order` |
| `/projects/:projectId/history` | `10_analysis_history` | `GET /api/v1/projects/{id}/analyses` |
| `/settings` | `11_settings` | `GET/PUT /api/v1/settings` |

---

## 8. Configuration & Environment Variables

Documented in `.env.example`:
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`
- `SERVER_PORT` (default `8080`)
- `PARSER_NODE_BINARY` (default `node`)
- `PARSER_SCRIPT_PATH` (default `../parser-service/dist/cli.js`)
- `PARSER_TIMEOUT_SECONDS` (default `120`)
- `UPLOAD_MAX_ARCHIVE_MB` (default `50`)
- `UPLOAD_MAX_EXTRACTED_MB` (default `250`)
- `UPLOAD_MAX_FILES` (default `5000`)
- `ANALYSIS_TEMP_DIR` (default OS temp `/codeatlas`)
- `ANALYSIS_POOL_CORE` / `ANALYSIS_POOL_MAX` / `ANALYSIS_QUEUE_CAPACITY`
- `CORS_ALLOWED_ORIGINS` (default `http://localhost:5173`)
