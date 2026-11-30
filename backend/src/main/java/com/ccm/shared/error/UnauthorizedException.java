package com.ccm.shared.error;

import org.springframework.http.HttpStatus;

/** Thrown when authentication fails (bad credentials, inactive user, bad token). */
public class UnauthorizedException extends ApiException {

    public UnauthorizedException(String code, String detail) {
        super(HttpStatus.UNAUTHORIZED, code, detail);
    }
}
