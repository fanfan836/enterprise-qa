package com.enterpriseqa.document.service;

import com.enterpriseqa.config.AppIndexProperties;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentRecord;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

@Service
public class TextChunkerService {

    private final AppIndexProperties indexProperties;

    public TextChunkerService(AppIndexProperties indexProperties) {
        this.indexProperties = indexProperties;
    }

    public List<ChunkDraft> chunkDocument(DocumentRecord record) {
        return chunkDocument(record, record.getChunkingMode());
    }

    public List<ChunkDraft> chunkDocument(DocumentRecord record, String mode) {
        Integer startPage = record.getIndexStartPage();
        Integer endPage = record.getIndexEndPage();
        if (startPage == null || endPage == null) {
            throw new IllegalArgumentException("未设置入库页码范围");
        }

        if ("policy".equals(mode)) {
            return PolicyClauseChunker.chunk(record, indexProperties.getChunkSize());
        }
        if ("policy_table".equals(mode)) {
            return ReviewedTableEvidence.enrich(record,
                    PolicyClauseChunker.chunk(record, indexProperties.getChunkSize()));
        }

        int chunkSize = Math.max(1, indexProperties.getChunkSize());
        int overlap = Math.max(0, Math.min(indexProperties.getChunkOverlap(), chunkSize - 1));
        int step = Math.max(1, chunkSize - overlap);

        List<ChunkDraft> drafts = new ArrayList<>();
        int chunkIndex = 1;

        // 按页独立分块，不跨页拼接，避免丢失原始页码定位
        for (DocumentPage page : record.getPages()) {
            if (page.pageNumber() < startPage || page.pageNumber() > endPage) {
                continue;
            }
            if (!page.hasText()) {
                continue;
            }

            String pageText = page.text();
            int offset = 0;
            while (offset < pageText.length()) {
                int end = Math.min(offset + chunkSize, pageText.length());
                String chunkText = pageText.substring(offset, end).strip();
                if (!chunkText.isEmpty()) {
                    String title = record.getOriginalFilename() + " · 第" + page.pageNumber() + "页";
                    drafts.add(new ChunkDraft(
                            chunkIndex,
                            page.pageNumber(),
                            title,
                            chunkText,
                            sha256Hex(chunkText)
                    ));
                    chunkIndex++;
                }
                if (end >= pageText.length()) {
                    break;
                }
                offset += step;
            }
        }

        return drafts;
    }

    public int chunkSize() {
        return indexProperties.getChunkSize();
    }

    public int chunkOverlap() {
        return indexProperties.getChunkOverlap();
    }

    private String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    public record ChunkDraft(
            int chunkIndex,
            int pageNumber,
            String title,
            String text,
            String contentHash
    ) {
    }
}
