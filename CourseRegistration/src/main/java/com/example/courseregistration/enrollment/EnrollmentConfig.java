package com.example.courseregistration.enrollment;

import java.util.Set;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EnrollmentConfig {

    @Bean
    CourseOffering courseOffering() {
        return new CourseOffering("CS101", "Introduction to Programming", 2, Set.of("CS100"));
    }
}
