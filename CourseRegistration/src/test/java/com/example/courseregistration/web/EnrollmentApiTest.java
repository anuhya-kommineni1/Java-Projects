package com.example.courseregistration.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class EnrollmentApiTest {

    @Autowired
    private MockMvc mockMvc;

    private void registerAndComplete(String learnerId, String courseId) throws Exception {
        mockMvc.perform(post("/api/learners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"" + learnerId + "\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/learners/" + learnerId + "/completions/" + courseId))
                .andExpect(status().isNoContent());
    }

    @Test
    void enrollWaitlistDropAndPromoteOverHttp() throws Exception {
        // offering CS101 requires CS100, capacity 2
        registerAndComplete("s1", "CS100");
        registerAndComplete("s2", "CS100");
        registerAndComplete("s3", "CS100");

        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"s1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENROLLED"));
        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"s2\"}"))
                .andExpect(jsonPath("$.status").value("ENROLLED"));
        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"s3\"}"))
                .andExpect(jsonPath("$.status").value("WAITLISTED"))
                .andExpect(jsonPath("$.waitlistPosition").value(1));

        mockMvc.perform(get("/api/offering"))
                .andExpect(jsonPath("$.enrolledCount").value(2))
                .andExpect(jsonPath("$.waitlistSize").value(1));

        // duplicate enroll -> 409
        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"s3\"}"))
                .andExpect(status().isConflict());

        // waitlisted learner cannot drop -> 409
        mockMvc.perform(delete("/api/enrollments/s3"))
                .andExpect(status().isConflict());

        // enrolled learner drops -> s3 promoted
        mockMvc.perform(delete("/api/enrollments/s1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.promotedLearnerId").value("s3"));

        mockMvc.perform(get("/api/enrollments/s3"))
                .andExpect(jsonPath("$.status").value("ENROLLED"));

        // repeated drop -> 409
        mockMvc.perform(delete("/api/enrollments/s1"))
                .andExpect(status().isConflict());
    }

    @Test
    void missingPrerequisiteReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/learners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"nopreq\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"nopreq\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PREREQUISITE_NOT_MET"));
    }

    @Test
    void unknownLearnerReturnsNotFound() throws Exception {
        mockMvc.perform(post("/api/enrollments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"learnerId\":\"ghost\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UNKNOWN_LEARNER"));
    }
}
