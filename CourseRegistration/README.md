# CourseRegistration

Minimal course enrollment service — Spring Boot 4, in-memory storage, single
course offering (`CS101`, capacity 2, prerequisite `CS100`). No database,
authentication, or frontend. See `docs/course-enrollment-design.md` for the
full design and `docs/api-commands.md` for copy-paste API commands.

## Run & test

```powershell
mvn spring-boot:run   # starts on http://localhost:8080
mvn test              # 15 tests
```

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
