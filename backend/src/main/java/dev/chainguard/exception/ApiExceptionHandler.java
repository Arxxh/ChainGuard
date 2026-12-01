package dev.chainguard.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.UUID;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ProblemDetail> notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler({ConflictException.class, DataIntegrityViolationException.class})
    ResponseEntity<ProblemDetail> conflict(Exception e) {
        return problem(HttpStatus.CONFLICT, "Operation conflicts with the current chain state");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> badRequest(IllegalArgumentException e) {
        return problem(HttpStatus.BAD_REQUEST, "Invalid request parameters or Unicode data");
    }

    @ExceptionHandler(DebugExecutionCancelledException.class)
    ResponseEntity<ProblemDetail> debugCancelled(DebugExecutionCancelledException exception) {
        HttpStatus status = exception.timedOut() ? HttpStatus.REQUEST_TIMEOUT : HttpStatus.CONFLICT;
        return problem(status, exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception e) {
        String errorId = UUID.randomUUID().toString();
        // Exception messages and stack traces may contain SQL parameters or user data.
        LOG.error("Request failure id={} type={}", errorId, e.getClass().getSimpleName());
        ProblemDetail detail =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected server error");
        detail.setProperty("errorId", errorId);
        return ResponseEntity.status(500).body(detail);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(ProblemDetail.forStatusAndDetail(status, message));
    }
}
