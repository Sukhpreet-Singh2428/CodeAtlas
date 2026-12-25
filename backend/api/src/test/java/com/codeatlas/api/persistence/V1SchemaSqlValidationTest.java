package com.codeatlas.api.persistence;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Always-on verification of the Flyway V1 migration script structure and invariants.
 * Live PostgreSQL migration/CRUD validation runs in {@link PostgresPersistenceIntegrationTest}
 * when DB_PASSWORD is provided.
 */
class V1SchemaSqlValidationTest {

    @Test
    void migrationDefinesAllRequiredTablesConstraintsAndIndexes() throws IOException {
        ClassPathResource resource = new ClassPathResource("db/migration/V1__initial_schema.sql");
        assertTrue(resource.exists(), "V1__initial_schema.sql must exist on classpath");
        String sql = resource.getContentAsString(StandardCharsets.UTF_8);

        for (String table : List.of(
                "CREATE TABLE projects",
                "CREATE TABLE analyses",
                "CREATE TABLE analysis_stage_events",
                "CREATE TABLE scc_groups",
                "CREATE TABLE source_files",
                "CREATE TABLE dependencies",
                "CREATE TABLE analysis_issues",
                "CREATE TABLE workspace_settings"
        )) {
            assertTrue(sql.contains(table), "Missing table definition: " + table);
        }

        assertTrue(sql.contains("ON DELETE CASCADE"));
        assertTrue(sql.contains("uq_projects_name_lower"));
        assertTrue(sql.contains("uq_analyses_project_snapshot"));
        assertTrue(sql.contains("uq_source_files_analysis_path"));
        assertTrue(sql.contains("ck_dependencies_resolved_target"));
        assertTrue(sql.contains("ck_workspace_settings_singleton"));
        assertTrue(sql.contains("INSERT INTO workspace_settings"));
        assertTrue(sql.contains("idx_dependencies_analysis_target"));
        assertTrue(sql.contains("idx_source_files_analysis_cycle"));
    }
}
