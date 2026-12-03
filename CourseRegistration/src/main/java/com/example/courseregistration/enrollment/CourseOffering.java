package com.example.courseregistration.enrollment;

import java.util.Set;

public record CourseOffering(String id, String title, int capacity, Set<String> prerequisites) {

    public CourseOffering {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        prerequisites = Set.copyOf(prerequisites);
    }
}
