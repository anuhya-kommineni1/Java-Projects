package com.example.courseregistration.enrollment;

/**
 * Snapshot of the course offering's current state, returned by
 * {@link EnrollmentService#offeringStatus()} and {@code GET /api/offering}.
 *
 * @param id            the offering's identifier (e.g. {@code "CS101"})
 * @param title         human-readable course title
 * @param capacity      maximum number of simultaneous enrollments
 * @param enrolledCount current number of enrolled learners (always <= capacity)
 * @param waitlistSize  number of learners currently on the FIFO waitlist
 */
public record OfferingStatus(String id, String title, int capacity, int enrolledCount, int waitlistSize) {
}
