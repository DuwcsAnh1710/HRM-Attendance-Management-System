package com.example.hrms;

import com.example.hrms.common.exception.GlobalExceptionHandler;
import com.example.hrms.features.hr.dto.EmployeeCreationRequest;
import com.example.hrms.features.hr.dto.EmployeeUpdateRequest;
import com.example.hrms.features.hr.dto.NfcIdentityUpdateRequest;
import com.example.hrms.features.hr.validation.CccdNumberValidator;
import jakarta.validation.Validation;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class CccdIdentityTest {

    @Test
    void cccdValidationNormalizesWhitespaceAndRejectsNonAsciiOrIncompleteNumbers() {
        var validator = new CccdNumberValidator();
        assertThat(CccdNumberValidator.normalize("  012345678901  ")).isEqualTo("012345678901");
        assertThat(CccdNumberValidator.normalize("   ")).isNull();
        assertThat(validator.isValid(" 012345678901 ", null)).isTrue();
        assertThat(validator.isValid(null, null)).isTrue();
        assertThat(validator.isValid("12345", null)).isFalse();
        assertThat(validator.isValid("A12345678901", null)).isFalse();
        assertThat(validator.isValid("０１２３４５６７８９０１", null)).isFalse();

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var beanValidator = factory.getValidator();
            assertThat(beanValidator.validateValue(EmployeeCreationRequest.class, "cccdNumber", "bad")).hasSize(1);
            assertThat(beanValidator.validateValue(EmployeeUpdateRequest.class, "cccdNumber", "bad")).hasSize(1);
            var request = new NfcIdentityUpdateRequest("  ", "Test", LocalDate.of(1990, 1, 1),
                    "M", LocalDate.of(2099, 1, 1), null, null, null, null, null);
            assertThat(beanValidator.validate(request)).extracting(v -> v.getPropertyPath().toString())
                    .containsExactly("cccdNumber");
        }
    }

    @Test
    void databaseDuplicateAfterPrecheckMapsToBusinessConflict() {
        var violation = new ConstraintViolationException("Duplicate", new SQLException("Duplicate", "23505"),
                "employees_cccd_number_key");
        var response = new GlobalExceptionHandler().handlingDataIntegrity(
                new DataIntegrityViolationException("Database constraint", violation));

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().getCode()).isEqualTo(1091);
    }
}
