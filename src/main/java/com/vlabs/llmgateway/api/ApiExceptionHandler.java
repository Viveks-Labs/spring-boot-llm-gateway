package com.vlabs.llmgateway.api;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.vlabs.llmgateway.provider.ProviderRejectedException;
import com.vlabs.llmgateway.routing.NoProviderAvailableException;

/**
 * Turns exceptions into readable JSON errors, so callers never see a Java stack trace.
 *
 * <p>The format is ProblemDetail, a web standard (RFC 9457) with status, title and detail.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    /** HTTP 503: no provider could answer. Lists the reason for each one, and when to try again if known. */
    @ExceptionHandler(NoProviderAvailableException.class)
    ResponseEntity<ProblemDetail> noProvider(NoProviderAvailableException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "No AI provider could answer");
        problem.setProperty("providers", e.reasons());
        ResponseEntity.BodyBuilder response = ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE);
        if (e.retryAfter() != null) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter().toSeconds()));
        }
        return response.body(problem);
    }

    /** HTTP 400: the AI service says that the request itself is wrong. */
    @ExceptionHandler(ProviderRejectedException.class)
    ProblemDetail rejected(ProviderRejectedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    /** HTTP 400: a value is missing or not allowed. Says which one. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<String> errors = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + " " + error.getDefaultMessage())
                .toList();
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, String.join("; ", errors));
        return handleExceptionInternal(e, problem, headers, status, request);
    }
}
