package com.example.courseregistration.enrollment;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public class Learner {

    private final String id;
    private final Set<String> completedCourses = new HashSet<>();

    public Learner(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public Set<String> completedCourses() {
        return Collections.unmodifiableSet(completedCourses);
    }

    void completeCourse(String courseId) {
        completedCourses.add(courseId);
    }

    void uncompleteCourse(String courseId) {
        completedCourses.remove(courseId);
    }
}
