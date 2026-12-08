package com.example.hrms.features.hr.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class CccdNumberValidator implements ConstraintValidator<CccdNumber, String> {

    private static final Pattern NUMBER = Pattern.compile("[0-9]{12}");

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        String normalized = normalize(value);
        return normalized == null || NUMBER.matcher(normalized).matches();
    }

    public static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
