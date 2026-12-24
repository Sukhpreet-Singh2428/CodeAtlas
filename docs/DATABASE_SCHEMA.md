# CodeAtlas — Database Schema Design

> **Engine:** PostgreSQL 18 (native local dev; Docker Compose option for portability)
> **Migrations:** Flyway (`backend/api/src/main/resources/db/migration/V1__initial_schema.sql`)
> **ORM:** Spring Data JPA / Hibernate (`ddl-auto: validate` in all non-scratch environments)

---

## 1. Entity-Relationship Diagram

```mermaid
erDiagram
    PROJECTS ||--o{ ANALYSES : "has snapshots"
    ANALYSES ||--o{ SOURCE_FILES : "captures"
    ANALYSES ||--o{ DEPENDENCIES : "records"
    ANALYSES ||--o{ ANALYSIS_ISSUES : "reports"
    ANALYSES ||--o{ ANALYSIS_STAGE_EVENTS : "tracks progress"
    ANALYSES ||--o{ SCC_GROUPS : "contains"
    SOURCE_FILES ||--o{ DEPENDENCIES : "imports (source)"
    SOURCE_FILES ||--o{ DEPENDENCIES : "imported by (target, nullable)"
    SCC_GROUPS ||--o{ SOURCE_FILES : "optional membership"

    PROJECTS {
        uuid id PK
        varchar name UK
        text description
        timestamptz created_at
        timestamptz updated_at
    }

    ANALYSES {
        uuid id PK
        uuid project_id FK
        int snapshot_number
        varchar status
        varchar current_stage
        varchar archive_filename
        bigint archive_size_bytes
        int processed_files
        int total_files
        int parsed_files
        int warning_files
        int failed_files
        int total_dependencies
        int resolved_dependencies
        int external_dependencies
        int unresolved_dependencies
        int scc_count
        int circular_group_count
        int files_in_cycles_count
        boolean is_acyclic
        bigint duration_ms
        text error_message
        timestamptz started_at
        timestamptz completed_at
        timestamptz created_at
    }

    SCC_GROUPS {
        uuid id PK
        uuid analysis_id FK
        int scc_index
        boolean is_cyclic
        boolean is_self_loop
        int member_count
        jsonb representative_cycle
    }

    SOURCE_FILES {
        uuid id PK
        uuid analysis_id FK
        uuid scc_group_id FK
        varchar relative_path
        varchar folder
        varchar file_name
        varchar language
        varchar extension
        bigint size_bytes
        int line_count
        varchar content_hash
        varchar parse_status
        boolean in_cycle
        int outgoing_count
        int incoming_count
        int unresolved_count
        jsonb exports_json
    }

    DEPENDENCIES {
        uuid id PK
        uuid analysis_id FK
        uuid source_file_id FK
        uuid target_file_id FK
        varchar original_specifier
        varchar dependency_type
        varchar resolution_status
        boolean is_type_only
        int source_line
        int source_column
        boolean is_cycle_edge
    }

    ANALYSIS_ISSUES {
        uuid id PK
        uuid analysis_id FK
        varchar issue_type
        varchar severity
        varchar file_path
        int line_number
        int column_number
        text message
        jsonb details_json
        timestamptz created_at
    }

    ANALYSIS_STAGE_EVENTS {
        uuid id PK
        uuid analysis_id FK
        varchar stage
        varchar status
        bigint duration_ms
        varchar detail
        timestamptz started_at
        timestamptz completed_at
    }

    WORKSPACE_SETTINGS {
        smallint id PK
        text ignored_directories
        text ignored_file_patterns
        text supported_extensions
        int max_archive_size_mb
        timestamptz updated_at
    }
```

---

## 2. Design Decisions & Integrity Rules

1. **Immutable Analysis Snapshots:** Every upload creates a new `analyses` row with a sequential `snapshot_number` unique per `project_id`. All `source_files`, `dependencies`, `analysis_issues`, `scc_groups`, and `analysis_stage_events` rows are scoped by `analysis_id`. Old snapshots are never overwritten.
2. **No Full Source Storage:** `source_files` stores metadata (`relative_path`, `size_bytes`, `line_count`, SHA-256 `content_hash`, `exports_json`) — never full source code text.
3. **Multi-Edge Preservation:** Multiple import statements connecting `A → B` (e.g., a value import on line 2 and a type import on line 3) are stored as **distinct rows** in `dependencies`, preserving exact line/column/kind metadata. The graph API aggregates them for rendering clarity.
4. **External vs Unresolved Distinction:** When `resolution_status` is `EXTERNAL`, `UNRESOLVED`, or `UNSUPPORTED_DYNAMIC`, `target_file_id` is `NULL` while `original_specifier` is preserved verbatim.
5. **Precomputed Graph Degrees:** `outgoing_count`, `incoming_count`, `unresolved_count`, `in_cycle`, and `scc_group_id` are computed by the Java graph engine during `GRAPH_ANALYSIS` and saved atomically with the snapshot for fast table sorting/filtering. Impact analysis and shortest paths are computed dynamically on demand via the Java graph engine (loading the snapshot's lightweight edge list into memory in milliseconds).
6. **Cascade Deletes:** Deleting a project cascades cleanly to all child analyses and snapshot rows (`ON DELETE CASCADE`).

---

## 3. Key Constraints & Check Rules

- `projects`: `UNIQUE (name)` (case-insensitive unique index on `LOWER(name)`).
- `analyses`:
  - `UNIQUE (project_id, snapshot_number)`
  - `CHECK (status IN ('QUEUED','RUNNING','COMPLETED','COMPLETED_WITH_WARNINGS','FAILED'))`
  - `CHECK (current_stage IN ('ARCHIVE_VALIDATION','SOURCE_DISCOVERY','AST_PARSING','DEPENDENCY_EXTRACTION','IMPORT_RESOLUTION','GRAPH_CONSTRUCTION','GRAPH_ANALYSIS','REPORT_GENERATION'))`
- `source_files`:
  - `UNIQUE (analysis_id, relative_path)`
  - `CHECK (parse_status IN ('PARSED','PARSED_WITH_WARNINGS','FAILED'))`
- `dependencies`:
  - `CHECK (resolution_status IN ('RESOLVED','EXTERNAL','UNRESOLVED','UNSUPPORTED_DYNAMIC'))`
  - `CHECK (source_line >= 0 AND source_column >= 0)`
  - `CHECK (resolution_status <> 'RESOLVED' OR target_file_id IS NOT NULL)`
- `analysis_issues`:
  - `CHECK (severity IN ('INFO','WARNING','ERROR'))`
- `workspace_settings`:
  - Singleton row with `id = 1` and `CHECK (id = 1)`.

---

## 4. Index Strategy

| Table | Index | Purpose |
|---|---|---|
| `analyses` | `(project_id, created_at DESC)` | Analysis history list & latest snapshot lookup |
| `analyses` | `(status)` | Active/running job queries |
| `source_files` | `(analysis_id, folder)` | Folder filter in File Explorer & Graph Explorer |
| `source_files` | `(analysis_id, in_cycle) WHERE in_cycle = true` | Partial index for cycle participant filtering |
| `source_files` | `(analysis_id, incoming_count DESC)` | Highest fan-in lookup & sorting |
| `dependencies` | `(analysis_id, source_file_id)` | Fast outgoing dependency lookup |
| `dependencies` | `(analysis_id, target_file_id) WHERE target_file_id IS NOT NULL` | Fast reverse-dependency lookup |
| `dependencies` | `(analysis_id, resolution_status)` | Unresolved / external filtering |
| `analysis_issues` | `(analysis_id, severity)` | Warning/error filtering |
| `scc_groups` | `(analysis_id, is_cyclic) WHERE is_cyclic = true` | Fast Circular Dependencies page query |
| `analysis_stage_events` | `UNIQUE (analysis_id, stage)` | Idempotent stage progress updates |

---

## 5. Transaction Boundaries

- **Enqueue analysis:** Single transaction inserts `analyses` (`QUEUED`) + 8 `analysis_stage_events` (`QUEUED`), then submits runnable to `ThreadPoolTaskExecutor` via `afterCommit` hook (so worker never races ahead of uncommitted row).
- **Stage updates:** Short `REQUIRES_NEW` transactions update `analyses.current_stage` / counters and corresponding `analysis_stage_events` row.
- **Finalize snapshot:** Single `@Transactional` write persists `scc_groups`, `source_files`, `dependencies`, `analysis_issues`, updates `analyses` summary fields + terminal status (`COMPLETED` or `COMPLETED_WITH_WARNINGS`). On exception, rolls back partial snapshot data and updates `analyses` to `FAILED` + `error_message` in a separate `REQUIRES_NEW` transaction.
