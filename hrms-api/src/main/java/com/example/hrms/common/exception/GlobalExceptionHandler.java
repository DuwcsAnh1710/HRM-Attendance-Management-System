package com.example.hrms.common.exception;

import com.example.hrms.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@ControllerAdvice
@Slf4j
public class GlobalExceptionHandler {
    @ExceptionHandler(value = Exception.class)
    public ResponseEntity<ApiResponse> handlingException(Exception ex) {
        log.error("Unhandled exception", ex);
        ApiResponse apiResponse = new ApiResponse();
        apiResponse.setCode(ErrorCode.UNCATEGORIZED_EXCEPTION.getCode());
        apiResponse.setMessage(ErrorCode.UNCATEGORIZED_EXCEPTION.getMessage());
        return ResponseEntity.status(500).body(apiResponse);
    }

    @ExceptionHandler(value = AppException.class)
    public ResponseEntity<ApiResponse> handlingAppException(AppException ex) {
        ErrorCode errorCode = ex.getErrorCode();
        org.springframework.http.HttpStatus status = switch (errorCode) {
            case UNAUTHENTICATED -> org.springframework.http.HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> org.springframework.http.HttpStatus.FORBIDDEN;
            case USER_NOT_EXISTED, EMPLOYEE_NOT_FOUND, LOCATION_NOT_FOUND, POLICY_NOT_FOUND, DEVICE_NOT_FOUND,
                    NOTIFICATION_NOT_FOUND ->
                org.springframework.http.HttpStatus.NOT_FOUND;
            case DEVICE_ALREADY_REVOKED, CCCD_NUMBER_IN_USE, CCCD_PROFILE_MISMATCH ->
                org.springframework.http.HttpStatus.CONFLICT;
            case LOGIN_RATE_LIMITED, PASSWORD_RECOVERY_RATE_LIMITED ->
                org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;
            default -> org.springframework.http.HttpStatus.BAD_REQUEST;
        };
        ApiResponse apiResponse = new ApiResponse();
        apiResponse.setCode(errorCode.getCode());
        apiResponse.setMessage(errorCode.getMessage());
        return ResponseEntity.status(status).body(apiResponse);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse> handlingDataIntegrity(DataIntegrityViolationException ex) {
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && "23505".equals(violation.getSQLState())
                    && "employees_cccd_number_key".equals(violation.getConstraintName())) {
                return handlingAppException(new AppException(ErrorCode.CCCD_NUMBER_IN_USE));
            }
        }
        return handlingException(ex);
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ApiResponse> handlingInvalidRequest(Exception ex) {
        return handlingAppException(new AppException(ErrorCode.INVALID_REQUEST));
    }

    @ExceptionHandler(org.springframework.security.authorization.AuthorizationDeniedException.class)
    public ResponseEntity<ApiResponse> handlingAccessDenied(
            org.springframework.security.authorization.AuthorizationDeniedException ex) {
        log.warn("Access denied: {}", ex.getMessage());
        ApiResponse apiResponse = new ApiResponse();
        apiResponse.setCode(ErrorCode.FORBIDDEN.getCode());
        apiResponse.setMessage(ErrorCode.FORBIDDEN.getMessage());
        return ResponseEntity.status(403).body(apiResponse);
    }

    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse> handlingValidation(MethodArgumentNotValidException ex) {
        String enumKey = ex.getFieldError().getDefaultMessage();
        ErrorCode errorCode = ErrorCode.INVALID_KEY;
        try {
            errorCode = ErrorCode.valueOf(enumKey);
        } catch (IllegalArgumentException e) {

        }
        ApiResponse apiResponse = new ApiResponse();

        apiResponse.setCode(errorCode.getCode());
        apiResponse.setMessage(errorCode.getMessage());

        return ResponseEntity.badRequest().body(apiResponse);
    }
}
