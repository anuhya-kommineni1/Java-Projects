package com.example.courseregistration.enrollment;

public record OfferingStatus(String id, String title, int capacity, int enrolledCount, int waitlistSize) {
}
