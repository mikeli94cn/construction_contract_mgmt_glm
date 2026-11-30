package com.ccm.shared.error;

import org.springframework.http.HttpStatus;

/** The caller is not allowed to perform the action on the resource. */
public class ForbiddenException extends ApiException {

    public ForbiddenException(String detail) {
        super(HttpStatus.FORBIDDEN, ErrorCodes.FORBIDDEN, detail);
    }
}
