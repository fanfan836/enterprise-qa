package com.enterpriseqa.qa.history;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class QaHistoryAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String sessionId;
    private String messageId;

    @BeforeEach
    void seedSession() {
        sessionId = UUID.randomUUID().toString();
        messageId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                """
                        INSERT INTO qa_sessions (id, username, document_id, title)
                        VALUES (?, 'employee', 'doc-test', '测试会话')
                        ON CONFLICT (id) DO NOTHING
                        """,
                sessionId
        );
        jdbcTemplate.update(
                """
                        INSERT INTO qa_messages (
                            id, session_id, question, answer, grounded, status, document_id,
                            chat_model, embedding_model, candidates_json, evidences_json
                        ) VALUES (?, ?, '测试问题', '测试回答', TRUE, 'ANSWERED', 'doc-test',
                                  'm', 'e', '[]'::jsonb, '[]'::jsonb)
                        ON CONFLICT (id) DO NOTHING
                        """,
                messageId,
                sessionId
        );
    }

    @Test
    void ownerCanListAndReadOwnSession() throws Exception {
        MockHttpSession session = login("employee", "employee123");

        mockMvc.perform(get("/api/qa/sessions").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id=='" + sessionId + "')]").exists());

        mockMvc.perform(get("/api/qa/sessions/" + sessionId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].question").value("测试问题"));

        mockMvc.perform(get("/api/qa/sessions/" + sessionId + "/messages/" + messageId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessRestricted").value(true))
                .andExpect(jsonPath("$.answer").value(""));
    }

    @Test
    void allAccessibleSessionMessageIsReadable() throws Exception {
        String allSessionId = UUID.randomUUID().toString();
        String allMessageId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                """
                        INSERT INTO qa_sessions (id, username, document_id, title)
                        VALUES (?, 'employee', '__ALL__', '跨库会话')
                        """,
                allSessionId
        );
        jdbcTemplate.update(
                """
                        INSERT INTO qa_messages (
                            id, session_id, question, answer, grounded, status, document_id,
                            chat_model, embedding_model, candidates_json, evidences_json
                        ) VALUES (?, ?, '出差报销', '10个工作日内', TRUE, 'ANSWERED', '__ALL__',
                                  'm', 'e', '[]'::jsonb, '[]'::jsonb)
                        """,
                allMessageId,
                allSessionId
        );

        MockHttpSession session = login("employee", "employee123");

        mockMvc.perform(get("/api/qa/sessions/" + allSessionId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].accessRestricted").value(false))
                .andExpect(jsonPath("$.messages[0].answerPreview").value("10个工作日内"));

        mockMvc.perform(get("/api/qa/sessions/" + allSessionId + "/messages/" + allMessageId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessRestricted").value(false))
                .andExpect(jsonPath("$.answer").value("10个工作日内"));
    }

    @Test
    void otherUserCannotReadSession() throws Exception {
        MockHttpSession adminSession = login("admin", "admin123");

        mockMvc.perform(get("/api/qa/sessions/" + sessionId).session(adminSession))
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedCannotAccessHistory() throws Exception {
        mockMvc.perform(get("/api/qa/sessions"))
                .andExpect(status().isUnauthorized());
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
