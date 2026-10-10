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

    @Autowired
    private QaHistoryRepository historyRepository;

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
    void legacyAllAccessibleMessageRequiresNewQuestion() throws Exception {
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
                .andExpect(jsonPath("$.messages[0].accessRestricted").value(true))
                .andExpect(jsonPath("$.messages[0].answerPreview").value(""));

        mockMvc.perform(get("/api/qa/sessions/" + allSessionId + "/messages/" + allMessageId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessRestricted").value(true))
                .andExpect(jsonPath("$.answer").value(""));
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

    @Test
    void sourceDocumentsAndEvidenceSurviveDatabaseRoundTrip() {
        var evidence = new com.enterpriseqa.qa.dto.AskResponse.Evidence(
                1, "c", 0, 68, "制度.pdf", "请假", "书面请假", 0.1, "doc-a");
        var response = new com.enterpriseqa.qa.dto.AskResponse("__ALL__", "问题", "回答", true,
                "ANSWERED", "m", "e", null, null, 1, 1, 0, 0, 0,
                java.util.List.of(evidence), java.util.List.of(evidence), 1, null, null)
                .withGenerationTraceId("test-root-trace")
                .withSourceDocumentIds(java.util.List.of("doc-a", "context-doc-b"));
        String id = UUID.randomUUID().toString();
        historyRepository.insertMessage(id, sessionId, response);
        var saved = historyRepository.findMessage(sessionId, id).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(saved.generationTraceId()).isEqualTo("test-root-trace");
        org.assertj.core.api.Assertions.assertThat(saved.sourceDocumentIds())
                .containsExactly("doc-a", "context-doc-b");
        org.assertj.core.api.Assertions.assertThat(saved.evidences().get(0).documentId()).isEqualTo("doc-a");
        org.assertj.core.api.Assertions.assertThat(historyRepository.listMessages(sessionId))
                .anyMatch(row -> id.equals(row.id()) && "test-root-trace".equals(row.generationTraceId()));
        org.assertj.core.api.Assertions.assertThat(historyRepository.listMessages(sessionId))
                .anyMatch(row -> id.equals(row.id()) && row.sourceDocumentIds().size() == 2);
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
