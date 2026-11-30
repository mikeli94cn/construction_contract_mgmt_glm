package com.ccm.shared.security;

import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** Returns RFC 7807 problem+json with 403 when a role check fails inside the filter chain. */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) {
        try {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            ErrorResponse body = new ErrorResponse(ErrorCodes.FORBIDDEN, "Forbidden",
                    HttpStatus.FORBIDDEN.value(), "You are not allowed to perform this action",
                    request.getRequestURI(), Instant.now(), null);
            objectMapper.writeValue(response.getOutputStream(), body);
        } catch (Exception ignored) {
            // response already committed; nothing else to do
        }
    }
}
