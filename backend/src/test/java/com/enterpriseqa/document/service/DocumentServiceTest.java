package com.enterpriseqa.document.service;

import com.enterpriseqa.config.AppIndexProperties;
import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.document.repository.InMemoryChunkRepository;
import com.enterpriseqa.document.dto.DocumentDetailResponse;
import com.enterpriseqa.document.dto.IndexRangeRequest;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.repository.JsonDocumentRepository;
import com.enterpriseqa.document.support.PdfTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DocumentServiceTest {

    @TempDir
    Path tempDir;

    private DocumentService documentService;

    @BeforeEach
    void setUp() throws Exception {
        AppStorageProperties properties = new AppStorageProperties();
        properties.setBaseDir(tempDir.toString());
        JsonDocumentRepository repository = new JsonDocumentRepository(properties);
        repository.init();
        AppIndexProperties indexProperties = new AppIndexProperties();
        InMemoryChunkRepository chunkRepository = new InMemoryChunkRepository();
        DocumentIndexService indexService = new DocumentIndexService(
                repository,
                chunkRepository,
                new TextChunkerService(indexProperties),
                org.mockito.Mockito.mock(com.enterpriseqa.embedding.OllamaEmbeddingService.class)
        );
        documentService = new DocumentService(repository, new PdfParseService(), indexService, properties);
    }

    @Test
    void shouldUploadAndPersistParsedPdf() throws Exception {
        Path pdf = tempDir.resolve("sample.pdf");
        PdfTestSupport.writeMultiPagePdf(pdf, List.of("Policy page 1", "Policy page 2"));
        byte[] content = PdfTestSupport.readAllBytes(pdf);

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "制度.pdf",
                "application/pdf",
                content
        );

        DocumentDetailResponse response = documentService.upload(file);

        assertThat(response.parseStatus()).isEqualTo(DocumentParseStatus.PARSED);
        assertThat(response.totalPages()).isEqualTo(2);
        assertThat(response.originalFilename()).isEqualTo("制度.pdf");
        assertThat(response.storageFilename()).endsWith(".pdf");
        assertThat(response.storageFilename()).doesNotContain("制度");
        assertThat(response.indexStartPage()).isEqualTo(1);
        assertThat(response.indexEndPage()).isEqualTo(2);
        assertThat(response.pages().get(0).pageNumber()).isEqualTo(1);
    }

    @Test
    void shouldUpdateIndexRangeWithoutChangingOriginalPages() throws Exception {
        Path pdf = tempDir.resolve("range.pdf");
        PdfTestSupport.writeMultiPagePdf(pdf, List.of("A", "B", "C", "D"));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "range.pdf",
                "application/pdf",
                PdfTestSupport.readAllBytes(pdf)
        );

        DocumentDetailResponse uploaded = documentService.upload(file);
        DocumentDetailResponse updated = documentService.updateIndexRange(
                uploaded.id(),
                new IndexRangeRequest(2, 3)
        );

        assertThat(updated.indexStartPage()).isEqualTo(2);
        assertThat(updated.indexEndPage()).isEqualTo(3);
        assertThat(updated.totalPages()).isEqualTo(4);
        assertThat(updated.pages().get(1).pageNumber()).isEqualTo(2);
    }
}
