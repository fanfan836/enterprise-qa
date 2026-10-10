package com.enterpriseqa.document.service;

import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentParseStatus;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

@Service
public class PdfParseService {

    private static final int MIN_TEXT_LENGTH = 1;

    public ParseOutcome parse(Path pdfPath) {
        try (PDDocument document = Loader.loadPDF(pdfPath.toFile())) {
            if (document.isEncrypted()) {
                return ParseOutcome.failure(
                        DocumentParseStatus.ENCRYPTED,
                        "PDF 已加密，本轮不支持解密或 OCR，请提供未加密文字型 PDF。"
                );
            }

            int totalPages = document.getNumberOfPages();
            if (totalPages == 0) {
                return ParseOutcome.failure(
                        DocumentParseStatus.NO_TEXT,
                        "PDF 不含可解析页面。"
                );
            }

            PDFTextStripper stripper = new PDFTextStripper();
            List<DocumentPage> pages = new ArrayList<>();
            boolean anyText = false;

            for (int pageNumber = 1; pageNumber <= totalPages; pageNumber++) {
                stripper.setStartPage(pageNumber);
                stripper.setEndPage(pageNumber);
                String text = stripper.getText(document);
                String normalized = text == null ? "" : text.strip();
                boolean hasText = normalized.length() >= MIN_TEXT_LENGTH;
                if (hasText) {
                    anyText = true;
                }
                pages.add(new DocumentPage(pageNumber, normalized, hasText));
            }

            if (!anyText) {
                return ParseOutcome.partial(
                        DocumentParseStatus.NO_TEXT,
                        "未能提取到可检索文字，可能是扫描件或图片型 PDF。本轮不实现 OCR。",
                        totalPages,
                        pages
                );
            }

            return ParseOutcome.success(totalPages, pages);
        } catch (IOException ex) {
            String message = ex.getMessage() == null ? "" : ex.getMessage().toLowerCase();
            if (message.contains("password") || message.contains("encrypted")) {
                return ParseOutcome.failure(
                        DocumentParseStatus.ENCRYPTED,
                        "PDF 已加密，本轮不支持解密或 OCR，请提供未加密文字型 PDF。"
                );
            }
            if (message.contains("header signature") || message.contains("not a pdf")) {
                return ParseOutcome.failure(
                        DocumentParseStatus.INVALID_FORMAT,
                        "文件不是有效的 PDF 格式。"
                );
            }
            return ParseOutcome.failure(
                    DocumentParseStatus.PARSE_FAILED,
                    "PDF 解析失败：" + ex.getMessage()
            );
        }
    }

    public record ParseOutcome(
            DocumentParseStatus status,
            String message,
            int totalPages,
            List<DocumentPage> pages
    ) {
        static ParseOutcome success(int totalPages, List<DocumentPage> pages) {
            return new ParseOutcome(
                    DocumentParseStatus.PARSED,
                    "解析成功",
                    totalPages,
                    pages
            );
        }

        static ParseOutcome partial(
                DocumentParseStatus status,
                String message,
                int totalPages,
                List<DocumentPage> pages
        ) {
            return new ParseOutcome(status, message, totalPages, pages);
        }

        static ParseOutcome failure(DocumentParseStatus status, String message) {
            return new ParseOutcome(status, message, 0, List.of());
        }
    }
}
