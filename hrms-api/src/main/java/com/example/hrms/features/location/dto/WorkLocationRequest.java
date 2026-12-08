package com.example.hrms.features.location.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record WorkLocationRequest(
        @NotBlank @Size(max = 30) String locationCode,
        @NotBlank @Size(max = 150) String locationName,
        @Size(max = 5000) String address,
        @NotNull @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 7) BigDecimal latitude,
        @NotNull @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 7) BigDecimal longitude,
        @Pattern(regexp = "ACTIVE|INACTIVE") String status) {
}
