# AI Audit Entry — 2026-12-03

- **Date:** 2026-12-03
- **Author:** Anuhya K
- **Reference:** none (no VCS initialized)

## Prompt

"Build a minimal, runnable course enrollment application from scratch…"
(full spec: single offering, capacity + prerequisite-gated enrollment, FIFO
waitlist, duplicate prevention, drop + automatic promotion with prerequisite
recheck, in-memory storage, focused tests, design doc, no unrelated changes.)

## AI Response

Implemented inside the existing Spring Boot project:

- `enrollment/` package: `CourseOffering`, `Learner`, `EnrollmentStatus`,
  `EnrollmentOutcome`, `DropResult`, `EnrollmentException`, `OfferingStatus`,
  `EnrollmentConfig` (offering `CS101`, capacity 2, prereq `CS100`), and
  `EnrollmentService` — all public methods `synchronized`; waitlist as
  `LinkedHashSet` (iteration order = FIFO); promotion scans in order, rechecks
  live prerequisites, skips ineligible learners without removing them.
- `web/` package: `EnrollmentController` (learner registration, completions,
  enroll/drop/status/offering endpoints) and `EnrollmentExceptionHandler`
  mapping reasons to 404/409/400.
- Tests: `EnrollmentServiceTest` (12 tests incl. 50-thread concurrency) and
  `EnrollmentApiTest` (3 MockMvc tests).
- `docs/course-enrollment-design.md`.
- `pom.xml`: added `spring-boot-starter-test` and
  `spring-boot-starter-webmvc-test` (Boot 4 moved `@AutoConfigureMockMvc` to
  `org.springframework.boot.webmvc.test.autoconfigure`).

## Decision

ACCEPTED

## Changes

- New files as listed above; no existing application files modified except
  `pom.xml` (test dependencies only).

## Verification

- `mvn test` → **PASS**: 15 tests, 0 failures (12 service + 3 API).
- Initial `mvn test` run **failed** at test-compile: `AutoConfigureMockMvc`
  package did not exist under Boot 4.2.0; fixed by adding
  `spring-boot-starter-webmvc-test` and updating the import; rerun passed.

## Notes

- Maven is not on PATH; builds used a downloaded Maven 3.9.16 in `/tmp`.
