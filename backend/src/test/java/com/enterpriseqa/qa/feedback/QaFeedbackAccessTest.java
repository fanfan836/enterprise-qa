package com.enterpriseqa.qa.feedback;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QaFeedbackAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String sessionId;
    private String messageId;
    private String feedbackId;

    @BeforeEach
    void seed() {
        sessionId = UUID.randomUUID().toString();
        messageId = UUID.randomUUID().toString();
        feedbackId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO qa_sessions (id, username, document_id, title) VALUES (?, 'employee', 'doc-x', '反馈测试')",
                sessionId
        );
        jdbcTemplate.update(
                """
                        INSERT INTO qa_messages (id, session_id, question, answer, grounded, status, document_id,
                            chat_model, embedding_model, candidates_json, evidences_json)
                        VALUES (?, ?, 'Q', 'A', TRUE, 'ANSWERED', 'doc-x', 'm', 'e', '[]'::jsonb, '[]'::jsonb)
                        """,
                messageId, sessionId
        );
        jdbcTemplate.update(
                """
                        INSERT INTO qa_feedbacks (id, username, session_id, message_id, category, description, status)
                        VALUES (?, 'employee', ?, ?, 'WRONG_ANSWER', '说明', 'PENDING')
                        """,
                feedbackId, sessionId, messageId
        );
    }

    @Test
    void employeeCanCreateAndViewOwnFeedback() throws Exception {
        MockHttpSession session = login("employee", "employee123");
        String newMessageId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                """
                        INSERT INTO qa_messages (id, session_id, question, answer, grounded, status, document_id,
                            chat_model, embedding_model, candidates_json, evidences_json)
                        VALUES (?, ?, 'Q2', 'A2', TRUE, 'ANSWERED', 'doc-x', 'm', 'e', '[]'::jsonb, '[]'::jsonb)
                        """,
                newMessageId, sessionId
        );

        mockMvc.perform(post("/api/qa/feedbacks")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sessionId":"%s","messageId":"%s","category":"INCOMPLETE","description":"缺材料"}
                                """.formatted(sessionId, newMessageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("INCOMPLETE"));

        mockMvc.perform(get("/api/qa/feedbacks").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists());

        mockMvc.perform(get("/api/qa/feedbacks/" + feedbackId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("employee"));
    }

    @Test
    void employeeCannotViewOthersFeedback() throws Exception {
        MockHttpSession adminSession = login("admin", "admin123");
        mockMvc.perform(get("/api/qa/feedbacks/" + feedbackId).session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminCanListAndReplyFeedback() throws Exception {
        MockHttpSession adminSession = login("admin", "admin123");

        mockMvc.perform(get("/api/qa/admin/feedbacks").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + feedbackId + "')]").exists());

        mockMvc.perform(get("/api/qa/admin/feedbacks/" + feedbackId).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedMessage.question").value("Q"));

        mockMvc.perform(patch("/api/qa/admin/feedbacks/" + feedbackId)
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status":"RESOLVED","adminReply":"已核查","resolutionNote":"制度条款已更新说明"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RESOLVED"))
                .andExpect(jsonPath("$.handledBy").value("admin"));
    }

    @Test
    void employeeCannotAccessAdminFeedbackEndpoints() throws Exception {
        MockHttpSession session = login("employee", "employee123");
        mockMvc.perform(get("/api/qa/admin/feedbacks").session(session))
                .andExpect(status().isForbidden());
    }

    private MockHttpSession login(String username, String password) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) login.getRequest().getSession();
    }
}
