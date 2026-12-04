package com.example.courseregistration.enrollment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

/**
 * Core enrollment engine. Designed for exactly ONE {@link CourseOffering}:
 * it holds a single {@code enrolled} set and a single {@code waitlist}, both
 * scoped implicitly to that offering.
 *
 * <p><b>Multi-course limitation:</b> scaling to multiple offerings by creating
 * one service instance per course is NOT feasible — learners and their course
 * completions are shared across offerings (a learner's {@code CS100}
 * completion satisfies the prerequisite of any offering that requires it),
 * and N service instances would duplicate that shared state or require a
 * second coordination layer.
 *
 * <p><b>Feasible evolution:</b> keep ONE service and partition the per-offering
 * state instead — e.g. a {@code Map<String, OfferingEnrollmentState>} where
 * each state owns its own {@code enrolled}/{@code waitlist} pair, with
 * {@code offeringId} added to the API methods. The shared {@code learners}
 * map and the single lock stay as they are.
 */
@Service
public class EnrollmentService {

    private final CourseOffering offering;
    private final Map<String, Learner> learners = new HashMap<>();
    // Per-offering state. Today there is exactly one offering, so these two
    // collections implicitly belong to `offering`. For multiple offerings they
    // would move inside a per-offering state object keyed by offering id.
    private final Set<String> enrolled = new LinkedHashSet<>();
    private final LinkedHashSet<String> waitlist = new LinkedHashSet<>();

    /**
     * Creates the service bound to a single course offering.
     *
     * @param offering the course offering this service manages (capacity,
     *                 prerequisites, title)
     */
    public EnrollmentService(CourseOffering offering) {
        this.offering = offering;
    }

    /**
     * Registers a learner so they can enroll. Idempotent — registering an
     * existing learner is a no-op.
     *
     * @param learnerId unique learner identifier
     */
    public synchronized void registerLearner(String learnerId) {
        learners.putIfAbsent(learnerId, new Learner(learnerId));
    }

    /**
     * Records that a learner has completed a course, which may satisfy
     * prerequisites of this offering.
     *
     * @param learnerId learner who completed the course
     * @param courseId  identifier of the completed course
     * @throws EnrollmentException with {@code UNKNOWN_LEARNER} if the learner
     *                        was never registered
     */
    public synchronized void addCompletion(String learnerId, String courseId) {
        requireLearner(learnerId).completeCourse(courseId);
    }

    /**
     * Removes a previously recorded course completion. Used when completion
     * records change; also makes promotion-time prerequisite rechecks
     * meaningful.
     *
     * @param learnerId learner whose completion record is removed
     * @param courseId  identifier of the course to un-complete
     * @throws EnrollmentException with {@code UNKNOWN_LEARNER} if the learner
     *                        was never registered
     */
    public synchronized void removeCompletion(String learnerId, String courseId) {
        requireLearner(learnerId).uncompleteCourse(courseId);
    }

    /**
     * Enrolls a learner in the offering, or places them on the FIFO waitlist
     * when the offering is full.
     *
     * <p>Checks, in order: learner exists → no active enrollment/waitlist
     * entry → prerequisites satisfied → seat available.
     *
     * @param learnerId learner requesting enrollment
     * @return {@link EnrollmentOutcome} — {@code ENROLLED}, or
     *         {@code WAITLISTED} with the 1-based waitlist position
     * @throws EnrollmentException with {@code UNKNOWN_LEARNER},
     *         {@code DUPLICATE_ENROLLMENT}, or {@code PREREQUISITE_NOT_MET}
     */
    public synchronized EnrollmentOutcome enroll(String learnerId) {
        Learner learner = requireLearner(learnerId);

        if (enrolled.contains(learnerId) || waitlist.contains(learnerId)) {
            throw new EnrollmentException(EnrollmentException.Reason.DUPLICATE_ENROLLMENT,
                    "learner already has an active enrollment or waitlist entry");
        }

        Set<String> missing = missingPrerequisites(learner);
        if (!missing.isEmpty()) {
            throw new EnrollmentException(EnrollmentException.Reason.PREREQUISITE_NOT_MET,
                    "missing prerequisites: " + missing);
        }

        if (enrolled.size() < offering.capacity()) {
            enrolled.add(learnerId);
            return EnrollmentOutcome.enrolled();
        }

        waitlist.add(learnerId);
        return EnrollmentOutcome.waitlisted(waitlistPosition(learnerId));
    }

    /**
     * Drops an enrolled learner and, if the waitlist is non-empty, promotes
     * the earliest currently-eligible waitlisted learner into the freed seat.
     *
     * @param learnerId learner dropping the course
     * @return {@link DropResult} with the dropped learner and the promoted
     *         learner (or {@code null} if nobody was promoted)
     * @throws EnrollmentException with {@code NOT_ENROLLED} if the learner is
     *         waitlisted, unknown, or was never enrolled — this also covers
     *         repeated drops
     */
    public synchronized DropResult drop(String learnerId) {
        if (!enrolled.remove(learnerId)) {
            if (waitlist.contains(learnerId)) {
                throw new EnrollmentException(EnrollmentException.Reason.NOT_ENROLLED,
                        "waitlisted learners cannot drop; only enrolled learners can drop");
            }
            throw new EnrollmentException(EnrollmentException.Reason.NOT_ENROLLED,
                    "learner is not currently enrolled");
        }
        return new DropResult(learnerId, promoteNextEligible());
    }

    /**
     * Returns a learner's current enrollment status, if any.
     *
     * @param learnerId learner to look up
     * @return {@code ENROLLED} or {@code WAITLISTED} (with position) outcome,
     *         or empty if the learner has no active record
     */
    public synchronized Optional<EnrollmentOutcome> statusOf(String learnerId) {
        if (enrolled.contains(learnerId)) {
            return Optional.of(EnrollmentOutcome.enrolled());
        }
        if (waitlist.contains(learnerId)) {
            return Optional.of(EnrollmentOutcome.waitlisted(waitlistPosition(learnerId)));
        }
        return Optional.empty();
    }

    /**
     * Returns a snapshot of the offering's capacity usage.
     *
     * @return {@link OfferingStatus} with enrolled and waitlist counts
     */
    public synchronized OfferingStatus offeringStatus() {
        return new OfferingStatus(offering.id(), offering.title(), offering.capacity(),
                enrolled.size(), waitlist.size());
    }

    /**
     * Promotes at most one waitlisted learner: scans the waitlist in FIFO
     * order and moves the first learner whose prerequisites are currently
     * satisfied into {@code enrolled}. Ineligible learners are skipped but
     * keep their waitlist positions.
     *
     * <p>Must be called while holding the service lock (from {@link #drop}).
     *
     * @return the promoted learner's id, or {@code null} if no eligible
     *         learner exists
     */
    private String promoteNextEligible() {
        for (Iterator<String> it = waitlist.iterator(); it.hasNext();) {
            String candidate = it.next();
            Learner learner = learners.get(candidate);
            if (learner != null && missingPrerequisites(learner).isEmpty()) {
                it.remove();
                enrolled.add(candidate);
                return candidate;
            }
        }
        return null;
    }

    /**
     * Computes which of the offering's prerequisites the learner has NOT
     * completed.
     *
     * @param learner the learner to check
     * @return set of missing prerequisite course ids (empty = all satisfied)
     */
    private Set<String> missingPrerequisites(Learner learner) {
        Set<String> missing = new HashSet<>(offering.prerequisites());
        missing.removeAll(learner.completedCourses());
        return missing;
    }

    /**
     * Finds a learner's 1-based position in the FIFO waitlist.
     *
     * @param learnerId learner on the waitlist
     * @return position, where 1 is next in line
     * @throws IllegalStateException if the learner is not on the waitlist
     */
    private int waitlistPosition(String learnerId) {
        int position = 1;
        for (String id : waitlist) {
            if (id.equals(learnerId)) {
                return position;
            }
            position++;
        }
        throw new IllegalStateException("learner is not on the waitlist");
    }

    /**
     * Looks up a registered learner or fails.
     *
     * @param learnerId learner to find
     * @return the {@link Learner}
     * @throws EnrollmentException with {@code UNKNOWN_LEARNER} if not found
     */
    private Learner requireLearner(String learnerId) {
        Learner learner = learners.get(learnerId);
        if (learner == null) {
            throw new EnrollmentException(EnrollmentException.Reason.UNKNOWN_LEARNER,
                    "unknown learner: " + learnerId);
        }
        return learner;
    }
}
