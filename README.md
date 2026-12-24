# CodeAtlas

**CodeAtlas — Codebase Intelligence & Dependency Impact Analyzer**

Static analysis tool for JavaScript and TypeScript codebases built around a framework-independent Java 21 graph-analysis engine, an isolated `@babel/parser` syntax-parsing adapter, PostgreSQL persistence, and a React + TypeScript + React Flow interface.

## Repository Structure

- `backend/analysis-core/` — Pure Java 21 graph data structures, algorithms, and dependency resolution (zero Spring or third-party graph-library dependencies).
- `backend/api/` — Spring Boot 3.4.3 REST API, archive ingestion, persistence, and orchestration layer.
- `parser-service/` — Isolated Node.js + TypeScript syntax-parsing adapter (`@babel/parser`).
- `frontend/` — React 18 + TypeScript + Vite + Tailwind CSS web application.
- `stitch_codeatlas_product_system/` — Source visual designs and design system reference.
- `docs/` — Architecture, API contract, database schema, algorithms, and development log.

## Local Development Prerequisites

- **Java 21 LTS** (set `JAVA_HOME` to your JDK 21 installation, e.g. `C:\Program Files\Java\jdk-21`).
- **Node.js >= 20** and **npm** (used for `parser-service/` and `frontend/`).
- **PostgreSQL 18** (required starting in Chunk 5).

## Quick Commands

### Backend (`backend/`)
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
cd backend
.\mvnw.cmd test
```

### Parser Service (`parser-service/`)
```powershell
cd parser-service
npm install
npm run build
npm test
```

### Frontend (`frontend/`)
```powershell
cd frontend
npm install
npm run build
npm test
npm run dev
```

## Documentation

- [PROJECT_PLAN.md](PROJECT_PLAN.md)
- [DECISIONS.md](DECISIONS.md)
- [TASK_LOG.md](TASK_LOG.md)
- [DESIGN.md](DESIGN.md)
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- [docs/API_CONTRACT.md](docs/API_CONTRACT.md)
- [docs/DATABASE_SCHEMA.md](docs/DATABASE_SCHEMA.md)
- [docs/ALGORITHMS.md](docs/ALGORITHMS.md)
- [docs/DEVELOPMENT_LOG.md](docs/DEVELOPMENT_LOG.md)
