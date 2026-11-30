package com.ccm.shared.security;

import com.ccm.shared.error.ErrorCodes;
import com.ccm.shared.error.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * Returns RFC 7807 problem+json with 401 when an unauthenticated request reaches a
 * protected resource (Phase 0 acceptance: `/api/v1/auth/*` protected paths answer 401 properly).
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) {
        try {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            ErrorResponse body = new ErrorResponse(ErrorCodes.UNAUTHORIZED, "Unauthorized",
                    HttpStatus.UNAUTHORIZED.value(), "Authentication required", request.getRequestURI(),
                    Instant.now(), null);
            objectMapper.writeValue(response.getOutputStream(), body);
        } catch (Exception ignored) {
            // response already committed; nothing else to do
        }
    }
}
