package com.example.courseregistration.enrollment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EnrollmentServiceTest {

    private static final String PREREQ = "CS100";

    private EnrollmentService service;

    @BeforeEach
    void setUp() {
        service = new EnrollmentService(new CourseOffering("CS101", "Intro", 2, Set.of(PREREQ)));
    }

    private void learnerWithPrereq(String id) {
        service.registerLearner(id);
        service.addCompletion(id, PREREQ);
    }

    @Test
    void enrollsWhenCapacityAvailable() {
        learnerWithPrereq("alice");

        EnrollmentOutcome outcome = service.enroll("alice");

        assertThat(outcome.status()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(outcome.waitlistPosition()).isNull();
    }

    @Test
    void waitlistsFifoWhenFull() {
        learnerWithPrereq("a");
        learnerWithPrereq("b");
        learnerWithPrereq("c");
        learnerWithPrereq("d");

        assertThat(service.enroll("a").status()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(service.enroll("b").status()).isEqualTo(EnrollmentStatus.ENROLLED);
        assertThat(service.enroll("c")).isEqualTo(EnrollmentOutcome.waitlisted(1));
        assertThat(service.enroll("d")).isEqualTo(EnrollmentOutcome.waitlisted(2));
    }

    @Test
    void rejectsDuplicateEnrollmentAndWaitlist() {
        learnerWithPrereq("a");
        learnerWithPrereq("b");
        learnerWithPrereq("c");
        service.enroll("a");
        service.enroll("b");
        service.enroll("c"); // waitlisted

        assertThatThrownBy(() -> service.enroll("a"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.DUPLICATE_ENROLLMENT);
        assertThatThrownBy(() -> service.enroll("c"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.DUPLICATE_ENROLLMENT);
    }

    @Test
    void rejectsEnrollmentWhenPrerequisiteMissing() {
        service.registerLearner("noPrereq");

        assertThatThrownBy(() -> service.enroll("noPrereq"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.PREREQUISITE_NOT_MET);
    }

    @Test
    void rejectsWaitlistJoinWhenPrerequisiteMissing() {
        learnerWithPrereq("a");
        learnerWithPrereq("b");
        service.enroll("a");
        service.enroll("b"); // capacity full
        service.registerLearner("noPrereq");

        assertThatThrownBy(() -> service.enroll("noPrereq"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.PREREQUISITE_NOT_MET);
    }

    @Test
    void rejectsEnrollForUnknownLearner() {
        assertThatThrownBy(() -> service.enroll("ghost"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.UNKNOWN_LEARNER);
    }

    @Test
    void enrolledLearnerCanDropAndRepeatedDropFails() {
        learnerWithPrereq("a");
        service.enroll("a");

        DropResult result = service.drop("a");

        assertThat(result.droppedLearnerId()).isEqualTo("a");
        assertThat(result.promotedLearnerId()).isNull();
        assertThat(service.statusOf("a")).isEmpty();
        assertThatThrownBy(() -> service.drop("a"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.NOT_ENROLLED);
    }

    @Test
    void waitlistedLearnerCannotDrop() {
        learnerWithPrereq("a");
        learnerWithPrereq("b");
        learnerWithPrereq("c");
        service.enroll("a");
        service.enroll("b");
        service.enroll("c"); // waitlisted

        assertThatThrownBy(() -> service.drop("c"))
                .isInstanceOf(EnrollmentException.class)
                .extracting(e -> ((EnrollmentException) e).reason())
                .isEqualTo(EnrollmentException.Reason.NOT_ENROLLED);
        assertThat(service.statusOf("c")).isPresent();
    }

    @Test
    void promotesInFifoOrder() {
        EnrollmentService oneSeat = new EnrollmentService(new CourseOffering("X", "X", 1, Set.of()));
        for (String id : new String[]{"a", "b", "c"}) {
            oneSeat.registerLearner(id);
        }
        oneSeat.enroll("a");
        oneSeat.enroll("b");
        oneSeat.enroll("c");

        DropResult result = oneSeat.drop("a");

        assertThat(result.promotedLearnerId()).isEqualTo("b");
        assertThat(oneSeat.statusOf("b")).hasValue(EnrollmentOutcome.enrolled());
        assertThat(oneSeat.statusOf("c")).hasValue(EnrollmentOutcome.waitlisted(1));
    }

    @Test
    void promotionSkipsIneligibleLearnerButKeepsPosition() {
        EnrollmentService oneSeat = new EnrollmentService(new CourseOffering("X", "X", 1, Set.of(PREREQ)));
        oneSeat.registerLearner("enrolled");
        oneSeat.registerLearner("skipMe");
        oneSeat.registerLearner("next");
        oneSeat.addCompletion("enrolled", PREREQ);
        oneSeat.addCompletion("skipMe", PREREQ);
        oneSeat.addCompletion("next", PREREQ);

        oneSeat.enroll("enrolled");
        oneSeat.enroll("skipMe"); // waitlist pos 1
        oneSeat.enroll("next");   // waitlist pos 2

        // skipMe becomes ineligible after joining the waitlist
        oneSeat.removeCompletion("skipMe", PREREQ);

        DropResult result = oneSeat.drop("enrolled");

        assertThat(result.promotedLearnerId()).isEqualTo("next");
        // skipMe retains waitlist position 1
        assertThat(oneSeat.statusOf("skipMe")).hasValue(EnrollmentOutcome.waitlisted(1));

        // when the seat opens again, skipMe is promoted once eligible again
        oneSeat.addCompletion("skipMe", PREREQ);
        DropResult second = oneSeat.drop("next");
        assertThat(second.promotedLearnerId()).isEqualTo("skipMe");
    }

    @Test
    void maintainsCapacityInvariant() {
        EnrollmentService small = new EnrollmentService(new CourseOffering("X", "X", 3, Set.of()));
        for (int i = 0; i < 10; i++) {
            small.registerLearner("l" + i);
        }
        for (int i = 0; i < 10; i++) {
            small.enroll("l" + i);
        }

        OfferingStatus status = small.offeringStatus();
        assertThat(status.enrolledCount()).isEqualTo(3);
        assertThat(status.waitlistSize()).isEqualTo(7);
    }

    @Test
    void concurrentEnrollmentsRespectCapacity() throws Exception {
        EnrollmentService small = new EnrollmentService(new CourseOffering("X", "X", 5, Set.of()));
        int threads = 50;
        for (int i = 0; i < threads; i++) {
            small.registerLearner("l" + i);
        }

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger enrolledCount = new AtomicInteger();
        AtomicInteger waitlistedCount = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            String id = "l" + i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    EnrollmentOutcome outcome = small.enroll(id);
                    if (outcome.status() == EnrollmentStatus.ENROLLED) {
                        enrolledCount.incrementAndGet();
                    } else {
                        waitlistedCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failures.incrementAndGet();
                }
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();

        assertThat(failures.get()).isZero();
        assertThat(enrolledCount.get()).isEqualTo(5);
        assertThat(waitlistedCount.get()).isEqualTo(threads - 5);
        assertThat(small.offeringStatus().enrolledCount()).isEqualTo(5);
        assertThat(small.offeringStatus().waitlistSize()).isEqualTo(threads - 5);
    }
}
