package com.enterpriseqa.document.service;

import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.support.PdfTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PdfParseServiceTest {

    @TempDir
    Path tempDir;

    private PdfParseService pdfParseService;

    @BeforeEach
    void setUp() {
        pdfParseService = new PdfParseService();
    }

    @Test
    void shouldPreserveOriginalPageNumbers() throws Exception {
        Path pdf = tempDir.resolve("pages.pdf");
        PdfTestSupport.writeMultiPagePdf(pdf, List.of("Page 1 content", "Page 2 content", "Page 3 content"));

        PdfParseService.ParseOutcome outcome = pdfParseService.parse(pdf);

        assertThat(outcome.status()).isEqualTo(DocumentParseStatus.PARSED);
        assertThat(outcome.totalPages()).isEqualTo(3);
        assertThat(outcome.pages()).extracting("pageNumber").containsExactly(1, 2, 3);
        assertThat(outcome.pages().get(0).text()).contains("Page 1 content");
        assertThat(outcome.pages().get(2).text()).contains("Page 3 content");
    }

    @Test
    void shouldDetectEncryptedPdf() throws Exception {
        Path pdf = tempDir.resolve("encrypted.pdf");
        PdfTestSupport.writeEncryptedPdf(pdf, "secret");

        PdfParseService.ParseOutcome outcome = pdfParseService.parse(pdf);

        assertThat(outcome.status()).isEqualTo(DocumentParseStatus.ENCRYPTED);
        assertThat(outcome.message()).contains("加密");
    }

    @Test
    void shouldDetectBlankPdfWithoutText() throws Exception {
        Path pdf = tempDir.resolve("blank.pdf");
        PdfTestSupport.writeBlankPdf(pdf, 2);

        PdfParseService.ParseOutcome outcome = pdfParseService.parse(pdf);

        assertThat(outcome.status()).isEqualTo(DocumentParseStatus.NO_TEXT);
        assertThat(outcome.totalPages()).isEqualTo(2);
        assertThat(outcome.pages()).hasSize(2);
        assertThat(outcome.message()).contains("扫描件");
    }

    @Test
    void shouldRejectInvalidPdfFormat() {
        Path fakePdf = tempDir.resolve("fake.pdf");
        try {
            java.nio.file.Files.writeString(fakePdf, "not a pdf");
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }

        PdfParseService.ParseOutcome outcome = pdfParseService.parse(fakePdf);

        assertThat(outcome.status()).isIn(DocumentParseStatus.INVALID_FORMAT, DocumentParseStatus.PARSE_FAILED);
    }
}
