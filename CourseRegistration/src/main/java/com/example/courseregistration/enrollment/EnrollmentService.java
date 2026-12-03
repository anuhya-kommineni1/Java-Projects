package com.example.courseregistration.enrollment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

@Service
public class EnrollmentService {

    private final CourseOffering offering;
    private final Map<String, Learner> learners = new HashMap<>();
    private final Set<String> enrolled = new LinkedHashSet<>();
    private final LinkedHashSet<String> waitlist = new LinkedHashSet<>();

    public EnrollmentService(CourseOffering offering) {
        this.offering = offering;
    }

    public synchronized void registerLearner(String learnerId) {
        learners.putIfAbsent(learnerId, new Learner(learnerId));
    }

    public synchronized void addCompletion(String learnerId, String courseId) {
        requireLearner(learnerId).completeCourse(courseId);
    }

    public synchronized void removeCompletion(String learnerId, String courseId) {
        requireLearner(learnerId).uncompleteCourse(courseId);
    }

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

    public synchronized Optional<EnrollmentOutcome> statusOf(String learnerId) {
        if (enrolled.contains(learnerId)) {
            return Optional.of(EnrollmentOutcome.enrolled());
        }
        if (waitlist.contains(learnerId)) {
            return Optional.of(EnrollmentOutcome.waitlisted(waitlistPosition(learnerId)));
        }
        return Optional.empty();
    }

    public synchronized OfferingStatus offeringStatus() {
        return new OfferingStatus(offering.id(), offering.title(), offering.capacity(),
                enrolled.size(), waitlist.size());
    }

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

    private Set<String> missingPrerequisites(Learner learner) {
        Set<String> missing = new HashSet<>(offering.prerequisites());
        missing.removeAll(learner.completedCourses());
        return missing;
    }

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

    private Learner requireLearner(String learnerId) {
        Learner learner = learners.get(learnerId);
        if (learner == null) {
            throw new EnrollmentException(EnrollmentException.Reason.UNKNOWN_LEARNER,
                    "unknown learner: " + learnerId);
        }
        return learner;
    }
}
