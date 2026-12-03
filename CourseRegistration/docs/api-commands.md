# Running & Testing CourseRegistration from the Terminal

To execute the project, first start the Spring Boot application, then call the
REST API with the commands below.

## 1. Start the application

```powershell
# From the project root (requires Maven; Java 17+)
mvn spring-boot:run
```

The server starts on **http://localhost:8080**. Wait for
`Started CourseRegistrationApplication` in the console.

Other useful Maven commands:

```powershell
mvn compile   # compile only
mvn test      # run the full test suite (15 tests)
```

## 2. API commands (PowerShell)

All examples assume the app is running on `localhost:8080`. The single course
offering is `CS101` and its prerequisite is `CS100`.

### Register a learner — `POST /api/learners`

```powershell
Invoke-RestMethod -Method POST -Uri "http://localhost:8080/api/learners" `
  -ContentType "application/json" -Body '{"learnerId":"demo1"}'
# -> 201 Created (no body)
```

### Record a completed course (prerequisite) — `PUT /api/learners/{id}/completions/{courseId}`

```powershell
Invoke-RestMethod -Method PUT `
  -Uri "http://localhost:8080/api/learners/demo1/completions/CS100"
# -> 204 No Content
```

### Enroll (or join waitlist) — `POST /api/enrollments`

```powershell
Invoke-RestMethod -Method POST -Uri "http://localhost:8080/api/enrollments" `
  -ContentType "application/json" -Body '{"learnerId":"demo1"}'
# -> {"status":"ENROLLED","waitlistPosition":null}
#    or {"status":"WAITLISTED","waitlistPosition":1} when full
```

### Check a learner's status — `GET /api/enrollments/{learnerId}`

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/enrollments/demo1"
# -> {"status":"ENROLLED","waitlistPosition":null}
```

### Check offering capacity — `GET /api/offering`

```powershell
Invoke-RestMethod -Uri "http://localhost:8080/api/offering"
# -> {"id":"CS101","title":"Introduction to Programming","capacity":2,
#     "enrolledCount":1,"waitlistSize":0}
```

### Drop an enrolled learner — `DELETE /api/enrollments/{learnerId}`

```powershell
Invoke-RestMethod -Method DELETE -Uri "http://localhost:8080/api/enrollments/demo1"
# -> {"droppedLearnerId":"demo1","promotedLearnerId":"demo3"}
#    promotedLearnerId is null when the waitlist is empty
```

### Remove a completion record — `DELETE /api/learners/{id}/completions/{courseId}`

```powershell
Invoke-RestMethod -Method DELETE `
  -Uri "http://localhost:8080/api/learners/demo1/completions/CS100"
# -> 204 No Content
```

## 3. Expected errors

| Situation | HTTP status | `code` |
|---|---|---|
| Enroll unknown learner | 404 | `UNKNOWN_LEARNER` |
| Enroll/waitlist twice | 409 | `DUPLICATE_ENROLLMENT` |
| Missing `CS100` completion | 400 | `PREREQUISITE_NOT_MET` |
| Drop a waitlisted/unknown/already-dropped learner | 409 | `NOT_ENROLLED` |

Example — duplicate enroll returns an error record:

```powershell
try {
  Invoke-RestMethod -Method POST -Uri "http://localhost:8080/api/enrollments" `
    -ContentType "application/json" -Body '{"learnerId":"demo1"}'
} catch {
  $_.ErrorDetails.Message
  # {"code":"DUPLICATE_ENROLLMENT","message":"learner already has an active enrollment or waitlist entry"}
}
```

## 4. curl equivalents (Git Bash / Linux / macOS)

```bash
curl -X POST http://localhost:8080/api/learners \
  -H "Content-Type: application/json" -d '{"learnerId":"demo1"}'

curl -X PUT http://localhost:8080/api/learners/demo1/completions/CS100

curl -X POST http://localhost:8080/api/enrollments \
  -H "Content-Type: application/json" -d '{"learnerId":"demo1"}'

curl http://localhost:8080/api/enrollments/demo1
curl http://localhost:8080/api/offering

curl -X DELETE http://localhost:8080/api/enrollments/demo1
curl -X DELETE http://localhost:8080/api/learners/demo1/completions/CS100
```
