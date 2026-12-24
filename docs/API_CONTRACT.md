# CodeAtlas — REST API Contract (`/api/v1`)

> **Status:** Chunk 0 Contract Specification (OpenAPI/Swagger generated from code in Chunk 7)
> **Base Path:** `/api/v1`
> **Content Type:** `application/json` (except archive upload: `multipart/form-data`)

---

## 1. Common Conventions

### 1.1 Directed Edge Semantics
Every graph and file relationship response strictly follows:
- `A → B` (`sourceFileId: A`, `targetFileId: B`) means **A imports/depends on B**.
- `dependencies` (outgoing) = files that **this file imports**.
- `dependents` (incoming / reverse) = files that **import this file**.

### 1.2 Standard Pagination Envelope
```json
{
  "content": [ ... ],
  "page": 0,
  "size": 25,
  "totalElements": 142,
  "totalPages": 6
}
```

### 1.3 Standard Error Envelope
Returned by `@RestControllerAdvice` for all `4xx`/`5xx` errors:
```json
{
  "timestamp": "2026-12-25T10:14:22Z",
  "status": 400,
  "error": "INVALID_ARCHIVE",
  "message": "Uploaded archive exceeds the configured 50 MB limit.",
  "path": "/api/v1/projects/8c.../analyses",
  "fieldErrors": [
    { "field": "name", "message": "Project name must be between 2 and 80 characters." }
  ]
}
```

### 1.4 HTTP Status Codes
| Code | Usage |
|---|---|
| `200 OK` | Reads, impact calculation, settings update |
| `201 Created` | Project creation (`POST /projects`) |
| `202 Accepted` | Async analysis job enqueued (`POST /projects/{id}/analyses`) |
| `204 No Content` | Deletion (`DELETE /projects/{id}`) |
| `400 Bad Request` | Validation error, corrupt/invalid ZIP, path traversal rejected |
| `404 Not Found` | Unknown project, analysis, or source file |
| `409 Conflict` | Duplicate project name, or querying graph endpoints before analysis finishes |
| `413 Payload Too Large` | Archive or extracted content exceeds limit |
| `422 Unprocessable Entity` | Valid ZIP but zero supported JS/TS source files discovered |
| `429 Too Many Requests` | Analysis executor queue full |
| `500 Internal Server Error` | Unexpected server error |

---

## 2. Health & Workspace Endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/actuator/health` | Spring Boot Actuator liveness/DB readiness |
| `GET` | `/api/v1/workspace/overview` | Aggregated dashboard metrics (total projects, latest analyzed files/edges/cycles, recent activity) |
| `GET` | `/api/v1/settings` | Get persisted workspace default exclusion rules & supported extensions |
| `PUT` | `/api/v1/settings` | Update workspace default exclusion rules & supported extensions |

---

## 3. Projects

| Method | Path | Description | Status |
|---|---|---|---|
| `POST` | `/api/v1/projects` | Create project metadata (`{ name, description? }`) | `201` |
| `GET` | `/api/v1/projects` | List projects with latest snapshot summary (`?q=&page=&size=`) | `200` |
| `GET` | `/api/v1/projects/{projectId}` | Get project details and latest analysis summary | `200` |
| `DELETE` | `/api/v1/projects/{projectId}` | Delete project and cascade all snapshots | `204` |
| `POST` | `/api/v1/projects/sample` | Create & enqueue real analysis of bundled `commerce-platform-mini` fixture | `202` |

### `POST /api/v1/projects` Response
```json
{
  "id": "b1f2c3d4-0000-4000-8000-000000000001",
  "name": "commerce-platform",
  "description": "Core checkout, user, and order domain services",
  "createdAt": "2026-12-25T10:10:00Z",
  "updatedAt": "2026-12-25T10:10:00Z",
  "latestAnalysis": null
}
```

---

## 4. Analyses

| Method | Path | Description | Status |
|---|---|---|---|
| `POST` | `/api/v1/projects/{projectId}/analyses` | Upload ZIP (`multipart/form-data`, part `file`, optional `ignoredDirs`, `ignoredPatterns`) and start async analysis | `202` |
| `GET` | `/api/v1/projects/{projectId}/analyses` | List immutable snapshots for a project (newest first, paginated) | `200` |
| `GET` | `/api/v1/analyses/{analysisId}` | Full status & live progress across all 8 pipeline stages | `200` |
| `GET` | `/api/v1/analyses/{analysisId}/summary` | Aggregated snapshot KPIs, language breakdown, highest fan-in file, warning/issue counts | `200` |

### `GET /api/v1/analyses/{analysisId}` Response (Progress Polling)
```json
{
  "id": "a9e8d7c6-0000-4000-8000-000000000002",
  "projectId": "b1f2c3d4-0000-4000-8000-000000000001",
  "snapshotNumber": 1,
  "status": "RUNNING",
  "currentStage": "IMPORT_RESOLUTION",
  "processedFiles": 108,
  "totalFiles": 142,
  "parsedFiles": 106,
  "warningFiles": 2,
  "failedFiles": 0,
  "totalDependencies": 318,
  "circularDependencyCount": 0,
  "stages": [
    { "stage": "ARCHIVE_VALIDATION", "status": "DONE", "durationMs": 180, "detail": "Archive verified" },
    { "stage": "SOURCE_DISCOVERY", "status": "DONE", "durationMs": 95, "detail": "142 files found" },
    { "stage": "AST_PARSING", "status": "DONE", "durationMs": 1120, "detail": "142 files parsed" },
    { "stage": "DEPENDENCY_EXTRACTION", "status": "DONE", "durationMs": 40, "detail": "318 import statements" },
    { "stage": "IMPORT_RESOLUTION", "status": "ACTIVE", "durationMs": null, "detail": "108 / 142" },
    { "stage": "GRAPH_CONSTRUCTION", "status": "QUEUED", "durationMs": null, "detail": null },
    { "stage": "GRAPH_ANALYSIS", "status": "QUEUED", "durationMs": null, "detail": null },
    { "stage": "REPORT_GENERATION", "status": "QUEUED", "durationMs": null, "detail": null }
  ],
  "startedAt": "2026-12-25T10:14:00Z",
  "completedAt": null,
  "durationMs": null,
  "errorMessage": null
}
```

### `GET /api/v1/analyses/{analysisId}/summary` Response
Includes: `totalFiles`, `parsedFiles`, `failedFiles`, `languageCounts` (`{ "ts": 138, "js": 4 }`), `totalDependencies`, `resolvedDependencies`, `externalDependencies`, `unresolvedDependencies`, `avgImportsPerFile`, `connectedComponentsCount`, `circularGroupCount`, `filesInCyclesCount`, `isAcyclic`, `highestFanInFile` (`{ fileId, relativePath, dependentCount }`), `issuesSummary` (`{ warnings, errors }`).

---

## 5. Source Files

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/v1/analyses/{analysisId}/files` | Paginated file list. Query: `?q=&folder=&parseStatus=&inCycle=&extension=&sort=&page=&size=` |
| `GET` | `/api/v1/analyses/{analysisId}/files/{fileId}` | File details: metadata, exports list, cycle membership (`sccId`), counts, issues |
| `GET` | `/api/v1/analyses/{analysisId}/files/{fileId}/dependencies` | Outgoing imports (internal resolved, external packages, unresolved) with line/col/kind |
| `GET` | `/api/v1/analyses/{analysisId}/files/{fileId}/dependents` | Incoming reverse dependencies (direct dependents) with line/col/kind |

---

## 6. Dependency Graph

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/v1/analyses/{analysisId}/graph` | Directed graph nodes and edges for React Flow |

**Query Parameters:**
- `filter`: `ALL` (default) | `CYCLES_ONLY` | `UNRESOLVED_ONLY`
- `folder`: optional path prefix (e.g., `src/services`)
- `focusFileId` + `depth` (1–5): optional subgraph neighborhood around a selected file
- `includeExternal`: `false` (default) | `true`
- `maxNodes`: optional guardrail (default `500`) returning `truncated: true` if capped

**Response:**
```json
{
  "analysisId": "a9e8...",
  "truncated": false,
  "totalGraphNodes": 142,
  "totalGraphEdges": 318,
  "nodes": [
    {
      "id": "f1...",
      "relativePath": "src/services/userService.ts",
      "fileName": "userService.ts",
      "folder": "src/services",
      "extension": ".ts",
      "language": "TypeScript",
      "parseStatus": "PARSED",
      "outgoingCount": 3,
      "incomingCount": 2,
      "unresolvedCount": 0,
      "inCycle": true,
      "sccId": 1,
      "lineCount": 184
    }
  ],
  "edges": [
    {
      "id": "e1...",
      "source": "f1...",
      "target": "f2...",
      "resolutionStatus": "RESOLVED",
      "statementCount": 2,
      "kinds": ["ES_NAMED"],
      "isCycleEdge": true
    }
  ]
}
```
*(Multiple import statements between the same pair of files are aggregated into one graph edge with `statementCount` and `kinds`, while individual statements remain persisted in `dependencies`.)*

---

## 7. Impact Analysis

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/analyses/{analysisId}/impact` | Compute reverse-graph BFS blast radius for a target file |

**Request Body** (exactly one identifier required):
```json
{
  "fileId": "f2...",
  "relativePath": null,
  "maxDepth": null
}
```

**Response:**
```json
{
  "targetFile": {
    "id": "f2...",
    "relativePath": "src/utils/validator.ts"
  },
  "totalGraphFiles": 142,
  "directDependentCount": 4,
  "transitiveDependentCount": 7,
  "totalAffectedCount": 11,
  "affectedPercentage": 7.75,
  "maxTraversalDepth": 4,
  "affectedFolders": ["src/services", "src/controllers", "src/routes", "src/middleware"],
  "inCycle": false,
  "directDependents": [
    {
      "fileId": "f1...",
      "relativePath": "src/services/userService.ts",
      "distance": 1,
      "importSpecifiers": ["../utils/validator"],
      "dependencyKinds": ["ES_NAMED"],
      "shortestPath": ["src/services/userService.ts", "src/utils/validator.ts"]
    }
  ],
  "transitiveDependents": [
    {
      "fileId": "f9...",
      "relativePath": "src/app.ts",
      "distance": 4,
      "shortestPath": [
        "src/app.ts",
        "src/routes/userRoutes.ts",
        "src/controllers/userController.ts",
        "src/services/userService.ts",
        "src/utils/validator.ts"
      ]
    }
  ]
}
```
*(Notice: `shortestPath` is always oriented in import direction `dependent → ... → targetFile` so developers read it naturally as "A imports B imports ... imports validator.ts".)*

---

## 8. Graph Findings (Cycles, SCCs, Topological Order)

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/v1/analyses/{analysisId}/cycles` | Circular dependency groups (non-trivial SCCs + self-loops) with representative cycle path & internal cycle edges |
| `GET` | `/api/v1/analyses/{analysisId}/components` | All strongly connected components from Tarjan's algorithm (`?cyclicOnly=false`) |
| `GET` | `/api/v1/analyses/{analysisId}/topological-order` | Kahn's topological sort result; returns `available: true` + `orderedFiles` if acyclic, or `available: false` + `blockedFiles` + `reason` if cyclic |

### `GET /api/v1/analyses/{analysisId}/topological-order` (When Cyclic)
```json
{
  "available": false,
  "isAcyclic": false,
  "reason": "Graph contains 2 cyclic strongly connected components involving 5 files. A complete topological ordering requires an acyclic graph.",
  "orderedFiles": [],
  "blockedFileCount": 5
}
```
*(Note: for clarity, when acyclic, `orderedFiles` lists dependencies first vs dependents first — explicitly labeled `orderDirection: "DEPENDENCY_FIRST"` or `"DEPENDENT_FIRST"` so there is zero ambiguity. We default to `"DEPENDENCY_FIRST"` — leaf modules with no outgoing imports appear first so build/change order is intuitive.)*
