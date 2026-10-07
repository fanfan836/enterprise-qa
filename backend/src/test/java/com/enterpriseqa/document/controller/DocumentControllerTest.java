package com.enterpriseqa.document.controller;

import com.enterpriseqa.document.repository.JsonDocumentRepository;
import com.enterpriseqa.document.support.PdfTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Path;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.test.context.ActiveProfiles("test")
@TestPropertySource(properties = "app.storage.base-dir=./target/test-data")
class DocumentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonDocumentRepository documentRepository;

    @BeforeEach
    void cleanStorage() throws Exception {
        documentRepository.init();
    }

    @Test
    void uploadShouldReturnParsedDocument() throws Exception {
        Path pdf = Path.of("target/test-upload.pdf");
        PdfTestSupport.writeMultiPagePdf(pdf, List.of("Controller test page 1", "Controller test page 2"));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "test.pdf",
                "application/pdf",
                PdfTestSupport.readAllBytes(pdf)
        );

        mockMvc.perform(multipart("/api/documents/upload").file(file).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parseStatus").value("PARSED"))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.pages[0].pageNumber").value(1))
                .andExpect(jsonPath("$.pages[0].text").value(containsString("page 1")));
    }

    @Test
    void uploadShouldRejectInvalidPdf() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "bad.pdf",
                "application/pdf",
                "not-a-pdf".getBytes()
        );

        mockMvc.perform(multipart("/api/documents/upload").file(file).with(user("admin").roles("ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("PDF")));
    }

    @Test
    void updateIndexRangeShouldValidateBounds() throws Exception {
        Path pdf = Path.of("target/test-range.pdf");
        PdfTestSupport.writeMultiPagePdf(pdf, List.of("1", "2", "3"));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "range.pdf",
                "application/pdf",
                PdfTestSupport.readAllBytes(pdf)
        );

        MvcResult uploadResult = mockMvc.perform(
                        multipart("/api/documents/upload").file(file).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").exists())
                .andReturn();

        String id = com.jayway.jsonpath.JsonPath.read(
                uploadResult.getResponse().getContentAsString(),
                "$.id"
        );

        mockMvc.perform(put("/api/documents/" + id + "/index-range")
                        .with(user("admin").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startPage\":2,\"endPage\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.indexStartPage").value(2))
                .andExpect(jsonPath("$.indexEndPage").value(2));
    }
}
