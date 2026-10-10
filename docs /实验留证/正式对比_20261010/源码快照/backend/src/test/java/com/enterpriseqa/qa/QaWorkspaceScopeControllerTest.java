package com.enterpriseqa.qa;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.qa.history.QaHistoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;
import static org.mockito.ArgumentMatchers.*;
import static org.assertj.core.api.Assertions.assertThat;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(QaWorkspaceController.class)
class QaWorkspaceScopeControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean RagQaService rag;
    @MockitoBean QaHistoryService history;

    @ParameterizedTest @ValueSource(ints = {400, 403})
    void scopeErrorsHaveReadableJsonEvenWhenClientAcceptsSse(int status) throws Exception {
        when(rag.resolveWorkspaceScope("kb"))
                .thenThrow(new ApiException(HttpStatus.valueOf(status), "请选择有权限的企业知识库"));
        mvc.perform(post("/api/qa/ask/stream").with(user("employee").roles("EMPLOYEE")).with(csrf())
                .accept(MediaType.TEXT_EVENT_STREAM).contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"问题\",\"knowledgeBaseId\":\"kb\"}"))
                .andExpect(status().is(status)).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("请选择有权限的企业知识库"));
        verifyNoInteractions(history);
    }

    @Test void invalidQuestionAlsoHasReadableJsonForSseClient() throws Exception {
        mvc.perform(post("/api/qa/ask/stream").with(user("employee").roles("EMPLOYEE")).with(csrf())
                .accept(MediaType.TEXT_EVENT_STREAM).contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\":\"\",\"knowledgeBaseId\":\"kb\"}"))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("question: 问题不能为空"));
        verifyNoInteractions(rag, history);
    }

    @Test void automaticallyResolvedCompanyIsFixedBeforeAsyncWorkStarts() {
        when(rag.resolveWorkspaceScope(null)).thenReturn("__KB__:company-a");
        when(history.loadConversationContext(null, "__KB__:company-a")).thenReturn(List.of());
        AskResponse response = new AskResponse("__KB__:company-a", "问题", "回答", true, "ANSWERED", "m", "e",
                null, null, 0, 0, 0, 0, 0, List.of(), List.of(), 0, null, null);
        when(rag.streamAskAcrossAccessible(any(), anyList(), any())).thenReturn(response);
        when(history.recordExchange(eq("__KB__:company-a"), any(), same(response))).thenReturn(response);
        new QaWorkspaceController(rag, history).askStream(new AskRequest("问题", 5, null));
        var request = org.mockito.ArgumentCaptor.forClass(AskRequest.class);
        verify(rag, timeout(2000)).streamAskAcrossAccessible(request.capture(), anyList(), any());
        assertThat(request.getValue().knowledgeBaseId()).isEqualTo("company-a");
        verify(history, timeout(2000)).recordExchange(eq("__KB__:company-a"), eq(request.getValue()), same(response));
    }
}
