package dev.chainguard.security;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Correlates the browser request with the trace emitted by the Java agent. No credentials are captured. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class TelemetryCorrelationFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Span span = Span.current();
        SpanContext context = span.getSpanContext();
        if (context.isValid()) {
            response.setHeader("X-Trace-Id", context.getTraceId());
            String debugId = request.getHeader("X-Debug-Id");
            if (debugId != null && debugId.matches("[a-fA-F0-9-]{36}")) {
                span.setAttribute("chainguard.debug.id", debugId);
            }
        }
        chain.doFilter(request, response);
    }
}
