package com.example.hrms.support;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.FileCopyUtils;

import java.nio.charset.StandardCharsets;

/**
 * One-time helper that applied the rebuilt full schema to hrms_test_db
 * (mirrors the production recovery path). Kept for reference; tests rely
 * on the schema being present (applied via backups/rebuild_schema.sql
 * through Flyway baseline v8).
 */
public final class TestDatabaseInit {
    private TestDatabaseInit() {
    }

    public static void main(String[] args) throws Exception {
        String sql = FileCopyUtils.copyToString(new java.io.InputStreamReader(
                new ClassPathResource("db/migration/rebuild_schema.sql").getInputStream(),
                StandardCharsets.UTF_8));
        new JdbcTemplate().execute(sql);
    }
}
