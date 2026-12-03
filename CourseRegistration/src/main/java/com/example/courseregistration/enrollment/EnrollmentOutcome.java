package com.example.courseregistration.enrollment;

public record EnrollmentOutcome(EnrollmentStatus status, Integer waitlistPosition) {

    public static EnrollmentOutcome enrolled() {
        return new EnrollmentOutcome(EnrollmentStatus.ENROLLED, null);
    }

    public static EnrollmentOutcome waitlisted(int position) {
        return new EnrollmentOutcome(EnrollmentStatus.WAITLISTED, position);
    }
}
