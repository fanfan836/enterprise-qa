package com.enterpriseqa.eval;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test")
class EvalControllerTest {
    @org.junit.jupiter.api.BeforeEach void clearAuthentication() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }
    @org.junit.jupiter.api.AfterEach void clearAfter() { clearAuthentication(); }
    @Autowired MockMvc mvc;
    @MockitoBean EvalBatchService batch;
    private MockHttpSession login(String username, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\""+username+"\",\"password\":\""+password+"\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession();
    }
    @Test void adminCanInspectDevelopmentGoldAndOldEndpointRemains() throws Exception {
        var session=login("admin","admin123");
        mvc.perform(get("/api/eval/test-sets/dev-v1").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.caseCount").value(20))
                .andExpect(jsonPath("$.split").value("development"))
                .andExpect(jsonPath("$.cases[0].standardAnswer").isNotEmpty());
        mvc.perform(get("/api/eval/sealed-test-set").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.caseCount").value(10));
    }
    @Test void employeeAndAnonymousCannotReadGold() throws Exception {
        mvc.perform(get("/api/eval/test-sets/dev-v1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/eval/test-sets/dev-v1").session(login("employee","employee123")))
                .andExpect(status().isForbidden());
    }
    @Test void invalidTopKAndUnknownSetAreRejected() throws Exception {
        var session=login("admin","admin123");
        mvc.perform(get("/api/eval/test-sets/missing").session(session)).andExpect(status().isBadRequest());
        mvc.perform(post("/api/eval/run").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"testSetId\":\"dev-v1\",\"topK\":0}"))
                .andExpect(status().isBadRequest());
    }
}
