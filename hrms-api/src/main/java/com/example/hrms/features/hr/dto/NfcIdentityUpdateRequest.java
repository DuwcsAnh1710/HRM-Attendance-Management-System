package com.example.hrms.features.hr.dto;

import com.example.hrms.features.hr.validation.CccdNumber;
import com.example.hrms.features.hr.validation.CccdNumberValidator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record NfcIdentityUpdateRequest(
        @NotBlank(message = "INVALID_CCCD_NUMBER") @CccdNumber String cccdNumber,
        @NotBlank @Size(max = 150) String fullName,
        @NotNull LocalDate dateOfBirth,
        @NotBlank(message = "INVALID_CCCD_GENDER") @Size(max = 20) String gender,
        @NotNull LocalDate cccdExpiryDate,
        @Size(max = 100) String nationality,
        @Size(max = 255) String placeOfOrigin,
        @Size(max = 500) String permanentAddress,
        LocalDate cccdIssueDate,
        @Pattern(regexp = "[a-fA-F0-9]{64}", message = "INVALID_CCCD_HASH") String chipDocumentHash) {

    public NfcIdentityUpdateRequest {
        cccdNumber = CccdNumberValidator.normalize(cccdNumber);
        fullName = optionalText(fullName);
        gender = optionalText(gender);
        nationality = optionalText(nationality);
        placeOfOrigin = optionalText(placeOfOrigin);
        permanentAddress = optionalText(permanentAddress);
        chipDocumentHash = optionalText(chipDocumentHash);
    }

    private static String optionalText(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
