-- CodeAtlas initial schema (PostgreSQL 18)
-- Immutable snapshot model: source files, dependencies, SCCs, issues, and stage events
-- are scoped by analysis_id and never overwritten across runs.

CREATE TABLE projects (
    id          UUID PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_projects_name_lower ON projects (LOWER(name));

CREATE TABLE analyses (
    id                      UUID PRIMARY KEY,
    project_id              UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    snapshot_number         INT NOT NULL,
    status                  VARCHAR(32) NOT NULL,
    current_stage           VARCHAR(40) NOT NULL,
    archive_filename        VARCHAR(255),
    archive_size_bytes      BIGINT NOT NULL DEFAULT 0,
    processed_files         INT NOT NULL DEFAULT 0,
    total_files             INT NOT NULL DEFAULT 0,
    parsed_files            INT NOT NULL DEFAULT 0,
    warning_files           INT NOT NULL DEFAULT 0,
    failed_files            INT NOT NULL DEFAULT 0,
    total_dependencies      INT NOT NULL DEFAULT 0,
    resolved_dependencies   INT NOT NULL DEFAULT 0,
    external_dependencies   INT NOT NULL DEFAULT 0,
    unresolved_dependencies INT NOT NULL DEFAULT 0,
    unsupported_dynamic_dependencies INT NOT NULL DEFAULT 0,
    scc_count               INT NOT NULL DEFAULT 0,
    circular_group_count    INT NOT NULL DEFAULT 0,
    files_in_cycles_count   INT NOT NULL DEFAULT 0,
    is_acyclic              BOOLEAN,
    duration_ms             BIGINT,
    error_message           TEXT,
    started_at              TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_analyses_project_snapshot UNIQUE (project_id, snapshot_number),
    CONSTRAINT ck_analyses_status CHECK (
        status IN ('QUEUED', 'RUNNING', 'COMPLETED', 'COMPLETED_WITH_WARNINGS', 'FAILED')
    ),
    CONSTRAINT ck_analyses_stage CHECK (
        current_stage IN (
            'ARCHIVE_VALIDATION',
            'SOURCE_DISCOVERY',
            'AST_PARSING',
            'DEPENDENCY_EXTRACTION',
            'IMPORT_RESOLUTION',
            'GRAPH_CONSTRUCTION',
            'GRAPH_ANALYSIS',
            'REPORT_GENERATION'
        )
    ),
    CONSTRAINT ck_analyses_counts_non_negative CHECK (
        snapshot_number > 0
        AND archive_size_bytes >= 0
        AND processed_files >= 0
        AND total_files >= 0
        AND parsed_files >= 0
        AND warning_files >= 0
        AND failed_files >= 0
    )
);

CREATE INDEX idx_analyses_project_created ON analyses (project_id, created_at DESC);
CREATE INDEX idx_analyses_status ON analyses (status);

CREATE TABLE analysis_stage_events (
    id           UUID PRIMARY KEY,
    analysis_id  UUID NOT NULL REFERENCES analyses(id) ON DELETE CASCADE,
    stage        VARCHAR(40) NOT NULL,
    status       VARCHAR(24) NOT NULL,
    duration_ms  BIGINT,
    detail       VARCHAR(255),
    started_at   TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,

    CONSTRAINT uq_stage_events_analysis_stage UNIQUE (analysis_id, stage),
    CONSTRAINT ck_stage_events_stage CHECK (
        stage IN (
            'ARCHIVE_VALIDATION',
            'SOURCE_DISCOVERY',
            'AST_PARSING',
            'DEPENDENCY_EXTRACTION',
            'IMPORT_RESOLUTION',
            'GRAPH_CONSTRUCTION',
            'GRAPH_ANALYSIS',
            'REPORT_GENERATION'
        )
    ),
    CONSTRAINT ck_stage_events_status CHECK (
        status IN ('QUEUED', 'ACTIVE', 'DONE', 'WARNING', 'FAILED')
    )
);

CREATE TABLE scc_groups (
    id                   UUID PRIMARY KEY,
    analysis_id          UUID NOT NULL REFERENCES analyses(id) ON DELETE CASCADE,
    scc_index            INT NOT NULL,
    is_cyclic            BOOLEAN NOT NULL,
    is_self_loop         BOOLEAN NOT NULL,
    member_count         INT NOT NULL,
    representative_cycle JSONB NOT NULL DEFAULT '[]'::jsonb,

    CONSTRAINT uq_scc_groups_analysis_index UNIQUE (analysis_id, scc_index),
    CONSTRAINT ck_scc_groups_member_count CHECK (member_count > 0)
);

CREATE INDEX idx_scc_groups_analysis_cyclic ON scc_groups (analysis_id, is_cyclic) WHERE is_cyclic = TRUE;

CREATE TABLE source_files (
    id               UUID PRIMARY KEY,
    analysis_id      UUID NOT NULL REFERENCES analyses(id) ON DELETE CASCADE,
    scc_group_id     UUID REFERENCES scc_groups(id) ON DELETE SET NULL,
    relative_path    VARCHAR(1024) NOT NULL,
    folder           VARCHAR(1024) NOT NULL DEFAULT '',
    file_name        VARCHAR(255) NOT NULL,
    language         VARCHAR(32) NOT NULL,
    extension        VARCHAR(16) NOT NULL,
    size_bytes       BIGINT NOT NULL DEFAULT 0,
    line_count       INT NOT NULL DEFAULT 0,
    content_hash     VARCHAR(64) NOT NULL DEFAULT '',
    parse_status     VARCHAR(32) NOT NULL,
    in_cycle         BOOLEAN NOT NULL DEFAULT FALSE,
    outgoing_count   INT NOT NULL DEFAULT 0,
    incoming_count   INT NOT NULL DEFAULT 0,
    unresolved_count INT NOT NULL DEFAULT 0,
    exports_json     JSONB NOT NULL DEFAULT '[]'::jsonb,

    CONSTRAINT uq_source_files_analysis_path UNIQUE (analysis_id, relative_path),
    CONSTRAINT ck_source_files_parse_status CHECK (
        parse_status IN ('PARSED', 'PARSED_WITH_WARNINGS', 'FAILED')
    ),
    CONSTRAINT ck_source_files_metrics_non_negative CHECK (
        size_bytes >= 0
        AND line_count >= 0
        AND outgoing_count >= 0
        AND incoming_count >= 0
        AND unresolved_count >= 0
    )
);

CREATE INDEX idx_source_files_analysis_folder ON source_files (analysis_id, folder);
CREATE INDEX idx_source_files_analysis_cycle ON source_files (analysis_id, in_cycle) WHERE in_cycle = TRUE;
CREATE INDEX idx_source_files_analysis_incoming ON source_files (analysis_id, incoming_count DESC);

CREATE TABLE dependencies (
    id                 UUID PRIMARY KEY,
    analysis_id        UUID NOT NULL REFERENCES analyses(id) ON DELETE CASCADE,
    source_file_id     UUID NOT NULL REFERENCES source_files(id) ON DELETE CASCADE,
    target_file_id     UUID REFERENCES source_files(id) ON DELETE CASCADE,
    original_specifier VARCHAR(1024) NOT NULL,
    dependency_type    VARCHAR(32) NOT NULL,
    resolution_status  VARCHAR(32) NOT NULL,
    is_type_only       BOOLEAN NOT NULL DEFAULT FALSE,
    source_line        INT NOT NULL DEFAULT 0,
    source_column      INT NOT NULL DEFAULT 0,
    is_cycle_edge      BOOLEAN NOT NULL DEFAULT FALSE,

    CONSTRAINT ck_dependencies_resolution_status CHECK (
        resolution_status IN ('RESOLVED', 'EXTERNAL', 'UNRESOLVED', 'UNSUPPORTED_DYNAMIC')
    ),
    CONSTRAINT ck_dependencies_resolved_target CHECK (
        resolution_status <> 'RESOLVED' OR target_file_id IS NOT NULL
    ),
    CONSTRAINT ck_dependencies_location_non_negative CHECK (
        source_line >= 0 AND source_column >= 0
    )
);

CREATE INDEX idx_dependencies_analysis_source ON dependencies (analysis_id, source_file_id);
CREATE INDEX idx_dependencies_analysis_target ON dependencies (analysis_id, target_file_id) WHERE target_file_id IS NOT NULL;
CREATE INDEX idx_dependencies_analysis_status ON dependencies (analysis_id, resolution_status);

CREATE TABLE analysis_issues (
    id            UUID PRIMARY KEY,
    analysis_id   UUID NOT NULL REFERENCES analyses(id) ON DELETE CASCADE,
    issue_type    VARCHAR(64) NOT NULL,
    severity      VARCHAR(16) NOT NULL,
    file_path     VARCHAR(1024),
    line_number   INT NOT NULL DEFAULT 0,
    column_number INT NOT NULL DEFAULT 0,
    message       TEXT NOT NULL,
    details_json  JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT ck_analysis_issues_severity CHECK (
        severity IN ('INFO', 'WARNING', 'ERROR')
    ),
    CONSTRAINT ck_analysis_issues_location_non_negative CHECK (
        line_number >= 0 AND column_number >= 0
    )
);

CREATE INDEX idx_analysis_issues_analysis_severity ON analysis_issues (analysis_id, severity);

CREATE TABLE workspace_settings (
    id                    SMALLINT PRIMARY KEY DEFAULT 1,
    ignored_directories   TEXT NOT NULL,
    ignored_file_patterns TEXT NOT NULL,
    supported_extensions  TEXT NOT NULL,
    max_archive_size_mb   INT NOT NULL DEFAULT 50,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    CONSTRAINT ck_workspace_settings_singleton CHECK (id = 1),
    CONSTRAINT ck_workspace_settings_max_archive CHECK (max_archive_size_mb > 0 AND max_archive_size_mb <= 500)
);

INSERT INTO workspace_settings (
    id,
    ignored_directories,
    ignored_file_patterns,
    supported_extensions,
    max_archive_size_mb
) VALUES (
    1,
    'node_modules,.git,dist,build,coverage,vendor,.next,out',
    '*.test.ts,*.spec.ts,*.test.tsx,*.spec.tsx,*.d.ts',
    '.ts,.tsx,.mts,.cts,.js,.jsx,.mjs,.cjs',
    50
);
