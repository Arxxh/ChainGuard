package dev.chainguard.security;

import dev.chainguard.service.ExecutionObservationService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.chainguard.exception.ConflictException;

import java.io.IOException;
import java.util.UUID;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@ConditionalOnProperty(name = "chainguard.debug.enabled", havingValue = "true")
public class ExecutionObservationFilter extends OncePerRequestFilter {
    private final ExecutionObservationService observations;
    private final ObjectMapper mapper;

    public ExecutionObservationFilter(ExecutionObservationService observations, ObjectMapper mapper) {
        this.observations = observations;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String identifier = request.getHeader("X-Debug-Id");
        if (identifier == null || !request.getServletPath().startsWith("/api/")
                || request.getServletPath().startsWith("/api/debug/")) {
            chain.doFilter(request, response);
            return;
        }
        try {
            if (!identifier.matches("[a-fA-F0-9-]{36}")) {
                throw new IllegalArgumentException("Invalid debug identifier");
            }
            String mode = request.getHeader("X-Debug-Mode");
            if (mode != null && !mode.equals("step") && !mode.equals("observe")) {
                throw new IllegalArgumentException("Debug mode must be step or observe");
            }
            observations.start(UUID.fromString(identifier), request.getMethod() + " " + request.getServletPath(),
                    "step".equals(mode));
        } catch (IllegalArgumentException | ConflictException error) {
            int status = error instanceof ConflictException ? 409 : 400;
            response.setStatus(status);
            response.setContentType("application/problem+json");
            mapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(
                    HttpStatus.valueOf(status), error.getMessage()));
            return;
        }
        response.setHeader("X-Debug-Id", identifier);
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            observations.finish(status);
        }
    }
}
