package com.ccm.shared.error;

import org.springframework.http.HttpStatus;

/**
 * A business rule was violated (e.g. invalid state transition, duplicate code).
 * Rendered as 409 CONFLICT by default.
 */
public class BusinessException extends ApiException {

    public BusinessException(String code, String detail) {
        super(HttpStatus.CONFLICT, code, detail);
    }

    public BusinessException(String code, String detail, HttpStatus status) {
        super(status, code, detail);
    }

    /**
     * A request violates a business validation rule that bean validation cannot express
     * (cross-field rules, value objects, unknown enum names): HTTP 400 + {@code VALIDATION_FAILED}.
     */
    public static BusinessException validation(String detail) {
        return new BusinessException(ErrorCodes.VALIDATION_FAILED, detail, HttpStatus.BAD_REQUEST);
    }
}
