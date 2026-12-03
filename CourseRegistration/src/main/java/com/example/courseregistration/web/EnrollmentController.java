package com.example.courseregistration.web;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.courseregistration.enrollment.DropResult;
import com.example.courseregistration.enrollment.EnrollmentOutcome;
import com.example.courseregistration.enrollment.EnrollmentService;
import com.example.courseregistration.enrollment.OfferingStatus;

@RestController
@RequestMapping("/api")
public class EnrollmentController {

    private final EnrollmentService service;

    public EnrollmentController(EnrollmentService service) {
        this.service = service;
    }

    public record LearnerRequest(String learnerId) {
    }

    @PostMapping("/learners")
    public ResponseEntity<Void> registerLearner(@RequestBody LearnerRequest request) {
        service.registerLearner(request.learnerId());
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PutMapping("/learners/{learnerId}/completions/{courseId}")
    public ResponseEntity<Void> addCompletion(@PathVariable String learnerId, @PathVariable String courseId) {
        service.addCompletion(learnerId, courseId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/learners/{learnerId}/completions/{courseId}")
    public ResponseEntity<Void> removeCompletion(@PathVariable String learnerId, @PathVariable String courseId) {
        service.removeCompletion(learnerId, courseId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/enrollments")
    public EnrollmentOutcome enroll(@RequestBody LearnerRequest request) {
        return service.enroll(request.learnerId());
    }

    @DeleteMapping("/enrollments/{learnerId}")
    public DropResult drop(@PathVariable String learnerId) {
        return service.drop(learnerId);
    }

    @GetMapping("/enrollments/{learnerId}")
    public ResponseEntity<EnrollmentOutcome> status(@PathVariable String learnerId) {
        Optional<EnrollmentOutcome> outcome = service.statusOf(learnerId);
        return outcome.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/offering")
    public OfferingStatus offering() {
        return service.offeringStatus();
    }
}
