# CourseRegistration

Minimal course enrollment service — Spring Boot 4, in-memory storage, single
course offering (`CS101`, capacity 2, prerequisite `CS100`). No database,
authentication, or frontend. See `docs/course-enrollment-design.md` for the
full design and `docs/api-commands.md` for copy-paste API commands.

## Run & test

### Option A — run `CourseRegistrationApplication.java` directly

`CourseRegistrationApplication.main()` calls `SpringApplication.run(...)`, so
you can start the app straight from the IDE:

1. Open `src/main/java/com/example/courseregistration/CourseRegistrationApplication.java`
2. Click the green **Run** arrow next to `main` (or right-click → *Run*).

Requirements: a JDK 17+ and the Maven dependencies resolved (import the
`pom.xml` as a Maven project first so Spring Boot is on the classpath).

### Option B — Maven from the terminal

```powershell
mvn spring-boot:run   # starts on http://localhost:8080
```

The server starts on **http://localhost:8080**. Wait for
`Started CourseRegistrationApplication` in the console.

### Build & test commands

```powershell
mvn compile   # compile only
mvn test      # run the full test suite (15 tests)
```

Tests live in `src/test/java`:
`EnrollmentServiceTest` (12 unit tests incl. concurrency) and
`EnrollmentApiTest` (3 MockMvc API tests).

## Happy flow — enroll a learner

```
Client                          Controller                  Service                     Store
  │ POST /api/learners {id} ──► registerLearner(id) ──────► learners.putIfAbsent(id, new Learner)
  │                              │                            │
  │ PUT .../completions/CS100 ──► addCompletion(id, CS100) ──► learner.completeCourse(CS100)
  │                              │                            │
  │ POST /api/enrollments {id} ► enroll(id) ────────────────► requireLearner → found?
  │                              │                            ├─ duplicate? → throw DUPLICATE
  │                              │                            ├─ missingPrerequisites? → throw PREREQ
  │                              │                            ├─ enrolled.size() < 2? ──yes──► enrolled.add(id)
  │                              │                            │                            return ENROLLED
  │                              │                            └──no──► waitlist.add(id)
  │                              │                                          return WAITLISTED(pos)
  │ ◄── 200 {"status":"ENROLLED"}│ ◄── EnrollmentOutcome ────┘
```

### Drop → promotion (still happy path)

```
DELETE /api/enrollments/{id} ──► drop(id)
                                   ├─ enrolled.remove(id) fails? → throw NOT_ENROLLED
                                   └─ success → promoteNextEligible()
                                        scans waitlist in FIFO order:
                                        first learner with prerequisites
                                        currently satisfied → move to enrolled
                                        ineligible learners: skipped, keep position
                                   return DropResult{dropped, promoted|null}
```

## Exception flow

```
EnrollmentService                         EnrollmentExceptionHandler
     │                                          │
     ├─ learner not registered ─► throw UNKNOWN_LEARNER ─┐
     ├─ already enrolled/waitlisted ─► throw DUPLICATE ──┤
     ├─ missing prerequisites ─► throw PREREQUISITE_NOT_MET ┤
     └─ drop non-enrolled ─► throw NOT_ENROLLED ──────────┤
                                                          ▼
                                          ex.reason() → switch → HTTP status
                                          UNKNOWN_LEARNER        → 404
                                          DUPLICATE_ENROLLMENT   → 409
                                          NOT_ENROLLED           → 409
                                          PREREQUISITE_NOT_MET   → 400
                                                          │
                                                          ▼
                                          {"code":"...","message":"..."} JSON
```

Key points:

- `EnrollmentException` is thrown **explicitly** by the service for each
  business-rule failure; it carries a `Reason` enum + message.
- The controller never catches it — `DispatcherServlet` routes it to the
  `@RestControllerAdvice` handler, which maps `reason` → HTTP status.
- Unexpected exceptions (e.g. `NullPointerException`) bypass the handler and
  produce a generic 500.

### How `EnrollmentException` reaches the handler

```
EnrollmentController.enroll()
        │  throws EnrollmentException
        ▼
DispatcherServlet catches it after controller method exits
        │
        ▼
HandlerExceptionResolver chain runs
        │
        ▼
ExceptionHandlerExceptionResolver finds a @RestControllerAdvice bean
(EnrollmentExceptionHandler) with an @ExceptionHandler
method whose parameter type matches the thrown exception
        │
        ▼
handle(EnrollmentException ex) is invoked via reflection,
receiving the exception instance
        │
        ▼
Returns ResponseEntity<ErrorResponse> → Spring serializes the body
to JSON and sends it with the mapped HTTP status
```

Three pieces work together:

- **`@RestControllerAdvice`** — marks the class as a global advisor for all
  `@RestController`s. Without it, `@ExceptionHandler` would only apply within
  the same controller.
- **`@ExceptionHandler(EnrollmentException.class)`** — declares "when this
  exception type escapes a controller, call this method." Spring inspects the
  thrown exception's type and finds the best match.
- **Return type `ResponseEntity<ErrorResponse>`** — gives full control: the
  `HttpStatus` (404/409/400 chosen by the `switch` on `ex.reason()`) and the
  JSON body `{"code": "...", "message": "..."}`.

Example: `enroll()` throws `DUPLICATE_ENROLLMENT` → the handler's switch maps
it to `CONFLICT` → client sees `409` with
`{"code":"DUPLICATE_ENROLLMENT","message":"..."}`. If no handler matched,
Spring's default would produce a generic 500 error instead.

## Prerequisite & waitlist assumptions

- **Prerequisites gate everything** — a learner must have every course in the
  offering's `prerequisites` set recorded as completed *before* they can
  enroll **or** join the waitlist. There is no "waitlist first, verify later"
  path.
- **Prerequisite = exact course-ID match** — satisfaction means the offering's
  prerequisite set is a subset of the learner's `completedCourses`. No
  equivalencies, waivers, or partial credit.
- **Completions are mutable** — `DELETE /api/learners/{id}/completions/{courseId}`
  can remove a completion at any time, which is what makes promotion-time
  rechecks meaningful.
- **One active entry per learner** — a learner can be `ENROLLED` **or**
  `WAITLISTED`, never both, and never twice in either state. Re-enrolling
  returns `409 DUPLICATE_ENROLLMENT`.
- **Only enrolled learners can drop** — waitlisted learners get
  `409 NOT_ENROLLED`; there is no "leave the waitlist" operation.
- **FIFO with skip, not removal** — when a seat opens, the waitlist is scanned
  from the front. The first learner whose prerequisites are *currently*
  satisfied is promoted.
- **Ineligible learner at the front of the queue** — if the earliest
  waitlisted learner no longer satisfies prerequisites (e.g., a completion
  was removed after they joined), they are **skipped**: the scan continues to
  the next learner, and the ineligible learner **keeps their original
  waitlist position** — they are not removed, demoted, or bumped. They become
  eligible again automatically once their completions are restored and a
  later seat opens.
- **At most one promotion per drop** — a drop frees exactly one seat, so
  exactly one learner is promoted (or none, if the waitlist is empty or every
  waitlisted learner is ineligible).

## Limitations & follow-up risks

- **In-memory only** — all learners, completions, enrollments, and waitlists
  are lost on restart; fine for a demo/assignment, not for production.
- **Single instance** — `synchronized` methods protect one JVM only; a second
  instance or horizontal scaling would break capacity/waitlist invariants.
- **Single hardcoded offering** — `EnrollmentConfig` defines `CS101`; adding
  courses requires the per-offering state refactor described in
  `EnrollmentService`'s Javadoc.
- **No persistence/audit of changes** — completion records can be added and
  removed with no history; there is no record of who changed what or when.
- **No authentication or authorization** — any client can register learners
  and enroll them; endpoints are wide open.
- **One active entry per learner (globally)** — a learner cannot be enrolled
  in this offering *and* waitlisted elsewhere under the current single-
  offering design; multi-offering support should scope this per offering.
- **Prerequisite model is simplistic** — only exact course-ID matching against
  completions; no equivalencies, waivers, or in-progress credit.
