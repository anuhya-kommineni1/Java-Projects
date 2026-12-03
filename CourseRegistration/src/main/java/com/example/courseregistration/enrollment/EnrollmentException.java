package com.example.courseregistration.enrollment;

public class EnrollmentException extends RuntimeException {

    public enum Reason {
        UNKNOWN_LEARNER,
        DUPLICATE_ENROLLMENT,
        PREREQUISITE_NOT_MET,
        NOT_ENROLLED
    }

    private final Reason reason;

    public EnrollmentException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
