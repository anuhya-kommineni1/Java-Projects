package com.example.courseregistration.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.example.courseregistration.enrollment.EnrollmentException;

@RestControllerAdvice
public class EnrollmentExceptionHandler {

    public record ErrorResponse(String code, String message) {
    }

    @ExceptionHandler(EnrollmentException.class)
    public ResponseEntity<ErrorResponse> handle(EnrollmentException ex) {
        HttpStatus status = switch (ex.reason()) {
            case UNKNOWN_LEARNER -> HttpStatus.NOT_FOUND;
            case DUPLICATE_ENROLLMENT, NOT_ENROLLED -> HttpStatus.CONFLICT;
            case PREREQUISITE_NOT_MET -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status)
                .body(new ErrorResponse(ex.reason().name(), ex.getMessage()));
    }
}
