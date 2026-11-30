package com.ccm.shared.error;

import org.springframework.http.HttpStatus;

/** Requested resource does not exist. */
public class NotFoundException extends ApiException {

    public NotFoundException(String resource, Object id) {
        super(HttpStatus.NOT_FOUND, ErrorCodes.NOT_FOUND, "%s %s was not found".formatted(resource, id));
    }
}
