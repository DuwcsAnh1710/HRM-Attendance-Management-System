package com.example.hrms;

import com.example.hrms.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

class HrmsApplicationTests extends AbstractIntegrationTest {
    @Autowired
    JdbcTemplate jdbc;

    @Test
    @Transactional
    void migratedSchemaAcceptsPendingReviewWithoutLegacyVerificationMethod() {
        String resultStatus = jdbc.queryForObject("""
                INSERT INTO checkin_attempts (employee_id, punch_type, verification_method, result_status)
                SELECT employee_id, 'CHECK_IN', 'GPS', 'PENDING_REVIEW'
                FROM employees
                WHERE employee_code = 'EMP_ADMIN'
                RETURNING result_status
                """, String.class);

        assertThat(resultStatus).isEqualTo("PENDING_REVIEW");
    }
}
