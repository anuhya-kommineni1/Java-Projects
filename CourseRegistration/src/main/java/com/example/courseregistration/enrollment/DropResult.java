package com.example.courseregistration.enrollment;

/**
 * Outcome of a successful {@link EnrollmentService#drop(String)} call.
 *
 * @param droppedLearnerId   the learner who dropped the course
 * @param promotedLearnerId  the waitlisted learner who was automatically enrolled
 *                           into the freed seat, or {@code null} if the waitlist
 *                           was empty or no waitlisted learner was currently
 *                           eligible (e.g., missing prerequisites)
 */
public record DropResult(String droppedLearnerId, String promotedLearnerId) {
}
