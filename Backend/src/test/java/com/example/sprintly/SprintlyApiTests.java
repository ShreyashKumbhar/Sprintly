package com.example.sprintly;

import com.example.sprintly.model.ProjectMember;
import com.example.sprintly.model.User;
import com.example.sprintly.model.UserRole;
import com.example.sprintly.repository.ProjectMemberRepository;
import com.example.sprintly.repository.ProjectRepository;
import com.example.sprintly.repository.TaskRepository;
import com.example.sprintly.repository.TaskStatusHistoryRepository;
import com.example.sprintly.repository.UserRepository;
import com.example.sprintly.repository.WorkflowStageRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SprintlyApiTests {
    private static final String PASSWORD = "PracticalPass123";

    @Autowired MockMvc mvc;
    ObjectMapper mapper = new ObjectMapper();
    @Autowired UserRepository users;
    @Autowired ProjectRepository projects;
    @Autowired ProjectMemberRepository members;
    @Autowired WorkflowStageRepository stages;
    @Autowired TaskRepository tasks;
    @Autowired TaskStatusHistoryRepository taskHistory;

    @BeforeEach
    void cleanDatabase() {
        taskHistory.deleteAll();
        tasks.deleteAll();
        members.deleteAll();
        stages.deleteAll();
        projects.deleteAll();
        users.deleteAll();
    }

    private String signup(String email, String username) throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "username", username, "password", PASSWORD))))
                .andExpect(status().isOk());
        return token(email);
    }

    private String token(String email) throws Exception {
        String response = mvc.perform(post("/api/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("token").asText();
    }

    private JsonNode createProject(String bearer, String name) throws Exception {
        String result = mvc.perform(post("/api/projects").header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("name", name, "description", "test fixture"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stages", hasSize(4)))
                .andExpect(jsonPath("$.memberCount").value(1))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(result);
    }

    private JsonNode createTask(String bearer, long projectId, long stageId, String title) throws Exception {
        String result = mvc.perform(post("/api/projects/{id}/tasks", projectId)
                        .header("Authorization", "Bearer " + bearer).contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("title", title, "priority", "high", "stageId", stageId))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(result);
    }

    @Test
    void signupCreatesAccountAndDuplicateEmailIsRejected() throws Exception {
        signup("auth@example.test", "auth_user");
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", "auth@example.test", "username", "other_user", "password", PASSWORD))))
                .andExpect(status().isBadRequest()).andExpect(content().string("Error: Email is already in use!"));
        org.junit.jupiter.api.Assertions.assertTrue(users.findByEmail("auth@example.test").isPresent());
    }

    @Test
    void validLoginReturnsJwtAndWrongPasswordIsRejected() throws Exception {
        signup("login@example.test", "login_user");
        mvc.perform(post("/api/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", "login@example.test", "password", PASSWORD))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty()).andExpect(jsonPath("$.email").value("login@example.test"));
        mvc.perform(post("/api/auth/signin").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", "login@example.test", "password", "wrong-password"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void protectedEndpointRejectsMissingAndInvalidJwt() throws Exception {
        mvc.perform(get("/api/test/me")).andExpect(status().isForbidden());
        mvc.perform(get("/api/test/me").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerCanCreateProjectAndRetrieveDefaultWorkflow() throws Exception {
        String bearer = signup("owner@example.test", "owner_user");
        JsonNode created = createProject(bearer, "API lifecycle project");
        mvc.perform(get("/api/projects/{id}", created.get("id").asLong()).header("Authorization", "Bearer " + bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("API lifecycle project"))
                .andExpect(jsonPath("$.stages[0].name").value("To Do"));
    }

    @Test
    void ownerCanCreateEditMoveAndDeleteTaskAndRecordStageRules() throws Exception {
        String bearer = signup("tasks@example.test", "tasks_user");
        JsonNode project = createProject(bearer, "Task lifecycle project");
        long projectId = project.get("id").asLong();
        long todo = project.get("stages").get(0).get("id").asLong();
        long doing = project.get("stages").get(1).get("id").asLong();
        long review = project.get("stages").get(2).get("id").asLong();
        JsonNode task = createTask(bearer, projectId, todo, "Initial title");
        long taskId = task.get("id").asLong();
        mvc.perform(put("/api/tasks/{id}", taskId).header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("title", "Edited title", "priority", "medium", "stageId", todo))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Edited title"));
        mvc.perform(patch("/api/tasks/{id}/move", taskId).header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("stageId", doing))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.stageId").value(doing));
        mvc.perform(delete("/api/projects/{projectId}/stages/{stageId}", projectId, doing).header("Authorization", "Bearer " + bearer))
                .andExpect(status().isConflict());
        mvc.perform(delete("/api/projects/{projectId}/stages/{stageId}", projectId, review).header("Authorization", "Bearer " + bearer))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/tasks/{id}", taskId).header("Authorization", "Bearer " + bearer)).andExpect(status().isNoContent());
    }

    @Test
    void invalidTaskAndViewerTaskMutationAreRejected() throws Exception {
        String ownerToken = signup("roles-owner@example.test", "roles_owner");
        JsonNode project = createProject(ownerToken, "Role project");
        long projectId = project.get("id").asLong();
        long todo = project.get("stages").get(0).get("id").asLong();
        JsonNode task = createTask(ownerToken, projectId, todo, "Protected task");
        String viewerToken = signup("viewer@example.test", "viewer_user");
        User viewer = users.findByEmail("viewer@example.test").orElseThrow();
        var projectEntity = projects.findById(projectId).orElseThrow();
        members.save(ProjectMember.builder().project(projectEntity).user(viewer).role(UserRole.viewer).build());

        mvc.perform(post("/api/projects/{id}/tasks", projectId).header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("title", " ", "priority", "low", "stageId", todo))))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/projects/{id}/tasks", projectId).header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("title", "Forbidden", "priority", "low", "stageId", todo))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/tasks/{id}", task.get("id").asLong()).header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("title", "Tampered", "priority", "low", "stageId", todo))))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/tasks/{id}", task.get("id").asLong()).header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void taskCreationAndStageDeletionCannotCrossProjectBoundary() throws Exception {
        String bearer = signup("boundary@example.test", "boundary_user");
        JsonNode first = createProject(bearer, "First project");
        JsonNode second = createProject(bearer, "Second project");
        long firstId = first.get("id").asLong();
        long otherStage = second.get("stages").get(0).get("id").asLong();
        mvc.perform(post("/api/projects/{id}/tasks", firstId).header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("title", "Cross-project", "priority", "low", "stageId", otherStage))))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/projects/{projectId}/stages/{stageId}", firstId, otherStage)
                        .header("Authorization", "Bearer " + bearer))
                .andExpect(status().isBadRequest());
    }
}
