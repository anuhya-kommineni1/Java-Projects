# Course Enrollment — Design

Minimal course enrollment service for a **single course offering**, built with
Spring Boot and in-memory storage. No database, frontend, authentication, or
payments.

## Service boundaries

```
HTTP clients
    │  JSON
    ▼
EnrollmentController / Learner endpoints   (web layer — thin, no logic)
    │
    ▼
EnrollmentService                            (all business rules, one lock)
    │
    ▼
In-memory stores: learners, enrolled set, waitlist (LinkedHashSet)
```

- **web/** — `EnrollmentController` exposes REST endpoints; translates
  `EnrollmentException` into HTTP status codes via `EnrollmentExceptionHandler`.
- **enrollment/** — domain model and `EnrollmentService`, which owns all state
  and invariants. The service is a plain class (constructor-injected
  `CourseOffering`), so it is unit-testable without Spring.
- **EnrollmentConfig** — defines the single `CourseOffering` bean
  (`CS101`, capacity 2, prerequisite `CS100`).

## API

| Method | Path | Description |
|---|---|---|
| POST | `/api/learners` | Register a learner (`{"learnerId": "..."}`) → 201 |
| PUT | `/api/learners/{id}/completions/{courseId}` | Record a completed course → 204 |
| DELETE | `/api/learners/{id}/completions/{courseId}` | Remove a completion record → 204 |
| POST | `/api/enrollments` | Enroll or waitlist (`{"learnerId": "..."}`) → `{status, waitlistPosition}` |
| DELETE | `/api/enrollments/{learnerId}` | Drop an enrolled learner → `{droppedLearnerId, promotedLearnerId}` |
| GET | `/api/enrollments/{learnerId}` | Current status → 200 or 404 |
| GET | `/api/offering` | Capacity, enrolled count, waitlist size |

### Error mapping (`EnrollmentException.Reason` → HTTP)

| Reason | Status |
|---|---|
| `UNKNOWN_LEARNER` | 404 |
| `DUPLICATE_ENROLLMENT` | 409 |
| `NOT_ENROLLED` (incl. repeated drops, waitlisted drops) | 409 |
| `PREREQUISITE_NOT_MET` | 400 |

## Data model

- `CourseOffering` — record: `id`, `title`, `capacity`, `prerequisites` (set of
  course IDs that must appear in the learner's completions).
- `Learner` — `id` + mutable set of `completedCourses`.
- `enrolled` — `LinkedHashSet<String>` of learner IDs (insertion order).
- `waitlist` — `LinkedHashSet<String>` of learner IDs; iteration order **is**
  the FIFO order. Position = index + 1.
- A learner has **at most one** active record: presence in `enrolled` XOR
  `waitlist`, enforced by the duplicate check in `enroll`.

## Invariants

1. `enrolled.size() <= offering.capacity()` — seats are only taken when
   `enrolled.size() < capacity`.
2. A learner appears in at most one of `enrolled` / `waitlist`.
3. Waitlist order never changes except removal of the promoted learner;
   skipped ineligible learners keep their positions.
4. Only learners in `enrolled` can drop.
5. Prerequisites are checked both at `enroll` time and again at promotion time.

## Enrollment & promotion logic

`enroll(learnerId)`:
1. Learner must be registered → else `UNKNOWN_LEARNER`.
2. Active record exists → `DUPLICATE_ENROLLMENT`.
3. Missing prerequisites → `PREREQUISITE_NOT_MET` (applies to enrolling *and*
   waitlisting).
4. Seat available → add to `enrolled`, return `ENROLLED`.
5. Otherwise append to `waitlist`, return `WAITLISTED` + position.

`drop(learnerId)`:
1. Not in `enrolled` → `NOT_ENROLLED` (covers waitlisted learners, unknown
   learners, and repeated drops).
2. Remove from `enrolled`, then `promoteNextEligible()`.

`promoteNextEligible()` scans the waitlist **in FIFO order** and promotes the
first learner whose prerequisites are *currently* satisfied (rechecked against
their live completion records — a learner whose completions changed since
joining is skipped but keeps their position). At most one promotion per drop,
since a drop frees exactly one seat.

## Concurrency

All public `EnrollmentService` methods are `synchronized` on the service
instance. Every check-and-act sequence (`enroll`, `drop` + promotion, status
reads) is atomic under that single intrinsic lock, so capacity and
duplicate-entry invariants hold under concurrent calls. This is the simplest
correct approach for an in-memory, single-offering service; it would need
replacement (e.g., fine-grained locks or a database) at multi-instance scale.
A 50-thread test verifies the capacity invariant under contention.

## Assumptions

- Exactly one course offering exists for the lifetime of the process.
- Learners are registered explicitly; completions are managed through the API
  (including removal, which is what makes promotion-time rechecks meaningful).
- Prerequisite satisfaction = offering's prerequisite set ⊆ learner's
  completed courses. No partial credit, course equivalencies, or waivers.
- Waitlist promotion happens synchronously inside `drop`; there is no
  background sweeper.
- State is volatile (in-memory); a restart loses all data.
