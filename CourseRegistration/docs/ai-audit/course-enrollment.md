# AI Usage Audit — Course Enrollment Application

Consolidated audit record for all AI-assisted engineering on this feature.
Supersedes nothing; complements the dated entries in `entries/` (append-only).

## Session 1 — Project bootstrap (2026-12-03)

### Prompt

> "Fix the annotation"

(Cursor was on `@SpringBootApplication` in `CourseRegistrationApplication.java`,
which the IDE flagged as unresolvable.)

### AI response / actions

Diagnosed the annotation was correct but Spring Boot was not on the classpath
(no `pom.xml`/`build.gradle`). Presented options; developer chose "Add Maven
Spring Boot setup". AI then:

- Created `pom.xml` (`spring-boot-starter-parent` 4.2.0, `spring-boot-starter-web`,
  Java 17, `spring-boot-maven-plugin`).
- Moved `CourseRegistrationApplication.java` to
  `com/example/courseregistration/` and fixed `package main.java` →
  `com.example.courseregistration`.
- Replaced `System.out.println("Hello")` with `SpringApplication.run(...)`.

### Decision

**EDITED** — developer selected the Maven approach via clarifying question;
package relocation and `main` rewrite were AI-initiated and accepted.

### Developer modifications

None beyond approving the approach. (Developer later corrected audit-entry
authorship to "Anuhya K".)

### Verification

- `mvn compile` (Maven 3.9.16, downloaded to `/tmp`; Maven not on PATH) →
  exit 0. IDE lint errors afterwards were stale language-server state pending
  re-index, not code errors.

## Session 2 — AI audit mechanism (2026-12-03)

### Prompt

> "Implement an AI Usage Audit Log in the existing repository…" (full spec:
> prompt/response/decision/changes/verification/reference per change,
> `docs/ai-audit/`, append-only, no fabrication, no secrets, sample entry.)

### AI response / actions

Created `docs/ai-audit/README.md` (rules + format + maintenance),
`docs/ai-audit/TEMPLATE.md`, and sample entry
`entries/2026-12-03-spring-boot-setup.md` documenting Session 1 with real data.
Deleted a stale IDE-recreated duplicate `CourseRegistrationApplication.java`
that would have broken compilation.

### Decision

**ACCEPTED**

### Verification

- `mvn compile` → exit 0 after all changes.
- Caveat reported: repo is not git-initialized, so "version-controlled" is
  pending `git init`.

## Session 3 — Course enrollment application (2026-12-03)

### Prompt

> "Build a minimal, runnable course enrollment application from scratch…"
> (single offering; enroll when capacity + prerequisites satisfied; FIFO
> waitlist; duplicate prevention; drop enrolled learner; auto-promotion of
> earliest eligible waitlisted learner with prerequisite recheck and skip-not-
> remove; clear results for invalid/repeated drops; in-memory; no frontend/DB/
> auth/payments; concurrent safety where practical; focused automated tests;
> `docs/course-enrollment-design.md`; run build and fix failures; do not
> modify unrelated functionality.)

### AI response / actions

- **Domain** (`enrollment/`): `CourseOffering` (record), `Learner`,
  `EnrollmentStatus`, `EnrollmentOutcome`, `DropResult`,
  `EnrollmentException` (reasons: `UNKNOWN_LEARNER`, `DUPLICATE_ENROLLMENT`,
  `PREREQUISITE_NOT_MET`, `NOT_ENROLLED`), `OfferingStatus`, `EnrollmentConfig`
  (offering `CS101`, capacity 2, prerequisite `CS100`), `EnrollmentService`.
- **Web** (`web/`): `EnrollmentController` (7 endpoints under `/api`) and
  `EnrollmentExceptionHandler` (404/409/400 mapping).
- **Tests**: `EnrollmentServiceTest` (12 tests) + `EnrollmentApiTest` (3 tests).
- **Docs**: `docs/course-enrollment-design.md`, pom test dependencies.
- Design choices: `synchronized` service methods (single intrinsic lock) for
  atomic check-and-act; `LinkedHashSet` waitlist (iteration order = FIFO);
  promotion rechecks live completion records inside `drop`.

### Decision

**ACCEPTED** — implemented as specified; no rejected alternatives recorded.
Developer later ran the app and exercised the API manually via PowerShell
(`Invoke-RestMethod`), confirming 201/204/ENROLLED/WAITLISTED/409 behaviors.

### Developer modifications

- Authorship corrected to "Anuhya K" in audit entries.
- No code modifications requested or made after implementation.

### Affected files

| File | Change |
|---|---|
| `pom.xml` | +`spring-boot-starter-test`, +`spring-boot-starter-webmvc-test` |
| `enrollment/*.java` (9 files) | new |
| `web/*.java` (2 files) | new |
| `EnrollmentServiceTest.java`, `EnrollmentApiTest.java` | new |
| `docs/course-enrollment-design.md` | new |
| `docs/ai-audit/**` | new |

### Verification performed (actual evidence)

- `mvn test` run 1 → **FAIL** at test-compile: `AutoConfigureMockMvc` package
  absent — Spring Boot 4 modularized web test support. Fixed by adding
  `spring-boot-starter-webmvc-test` and updating the import to
  `org.springframework.boot.webmvc.test.autoconfigure`.
- `mvn test` run 2 → **PASS**: `Tests run: 15, Failures: 0, Errors: 0` —
  12 service tests + 3 API tests, BUILD SUCCESS (49s).
- `mvn spring-boot:run` → app started on port 8080; live smoke test:
  `GET /api/offering` → capacity 2; learner register 201, completion 204,
  enroll → `ENROLLED`, `enrolledCount: 1`.
- Manual PowerShell checks confirmed: duplicate enroll → 409,
  waitlisted drop → 409, prereq missing → 400.

## Acceptance criteria → test mapping

| # | Criterion | Evidence |
|---|---|---|
| 1 | Enroll when capacity + prereqs satisfied | `enrollsWhenCapacityAvailable`, `rejectsEnrollmentWhenPrerequisiteMissing`, `rejectsWaitlistJoinWhenPrerequisiteMissing`, `enrollWaitlistDropAndPromoteOverHttp` |
| 2 | FIFO waitlisting when full | `waitlistsFifoWhenFull`, `promotesInFifoOrder` |
| 3 | Duplicate enrollment/waitlist prevention | `rejectsDuplicateEnrollmentAndWaitlist` (+ API 409 check) |
| 4 | Drop enrolled learner only | `enrolledLearnerCanDropAndRepeatedDropFails`, `waitlistedLearnerCannotDrop` |
| 5 | Auto-promotion, earliest eligible, prereq recheck, skip retains position | `promotesInFifoOrder`, `promotionSkipsIneligibleLearnerButKeepsPosition` |
| 6 | Clear results for invalid/repeated drops | `enrolledLearnerCanDropAndRepeatedDropFails`, `waitlistedLearnerCannotDrop`, `rejectsEnrollForUnknownLearner` |
| 7 | Concurrency safety / invariants | `concurrentEnrollmentsRespectCapacity` (50 threads → exactly 5 enrolled/45 waitlisted), `maintainsCapacityInvariant` |

All 7 criteria covered by automated tests; all pass.

## Limitations / risks

- In-memory state is lost on restart; single instance only (synchronized
  methods do not coordinate across instances).
- `removeCompletion` exists mainly to exercise promotion-time recheck; no
  audit/history of completion changes.
- No persistence, pagination, or offering management API (single hardcoded
  offering per spec).
- Repo still not git-initialized — audit trail is only "version-controlled"
  once committed.
