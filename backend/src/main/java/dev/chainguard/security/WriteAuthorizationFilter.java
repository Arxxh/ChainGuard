package dev.chainguard.security;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.chainguard.config.SecurityProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Set;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WriteAuthorizationFilter extends OncePerRequestFilter {
    private final byte[] token;
    private final ObjectMapper mapper;

    public WriteAuthorizationFilter(SecurityProperties properties, ObjectMapper mapper) {
        this.mapper = mapper;
        try {
            String value =
                    Files.readString(properties.writeTokenFile(), StandardCharsets.US_ASCII)
                            .strip();
            if (!value.matches("[A-Za-z0-9_-]{43,128}")) {
                throw new IllegalArgumentException();
            }
            token = value.getBytes(StandardCharsets.US_ASCII);
        } catch (Exception e) {
            throw new IllegalStateException(
                    "A strong external write token file is required (43-128 URL-safe characters)");
        }
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        // Protect every non-safe method, including requests to future routes.
        boolean needsAuthorization =
                !Set.of("GET", "HEAD", "OPTIONS").contains(request.getMethod())
                        || request.getServletPath().startsWith("/api/debug/")
                        || request.getHeader("X-Debug-Id") != null;
        if (needsAuthorization) {
            String authorization = request.getHeader("Authorization");
            byte[] supplied = new byte[0];
            if (authorization != null && authorization.startsWith("Bearer ")) {
                supplied = authorization.substring(7).getBytes(StandardCharsets.US_ASCII);
            }
            if (!MessageDigest.isEqual(token, supplied)) {
                response.setStatus(401);
                response.setHeader("WWW-Authenticate", "Bearer");
                response.setContentType("application/problem+json");
                mapper.writeValue(
                        response.getOutputStream(),
                        ProblemDetail.forStatusAndDetail(
                                org.springframework.http.HttpStatus.UNAUTHORIZED,
                                "A valid bearer token is required for writes and backend inspection"));
                return;
            }
            if (request.getContentLengthLong() > 65536) {
                response.setStatus(413);
                response.setContentType("application/problem+json");
                mapper.writeValue(
                        response.getOutputStream(),
                        ProblemDetail.forStatusAndDetail(
                                org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE,
                                "Request body is too large"));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
