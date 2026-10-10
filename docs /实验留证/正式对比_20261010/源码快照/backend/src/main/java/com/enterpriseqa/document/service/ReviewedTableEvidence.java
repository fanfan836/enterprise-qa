package com.enterpriseqa.document.service;

import com.enterpriseqa.document.model.DocumentRecord;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/** Human-reviewed table transcriptions, bound to the exact source PDF, never guessed from text. */
final class ReviewedTableEvidence {
    private static final byte[] SOURCE = readSource();
    private static final Registry REGISTRY = parseSource();

    static List<TextChunkerService.ChunkDraft> enrich(DocumentRecord document,
                                                    List<TextChunkerService.ChunkDraft> clauses) {
        List<Table> tables = REGISTRY.tables().stream()
                .filter(t -> t.fileHash().equals(document.getFileHash()))
                .filter(t -> t.pageNumber() >= document.getIndexStartPage()
                        && t.pageNumber() <= document.getIndexEndPage()).toList();
        List<TextChunkerService.ChunkDraft> result = new ArrayList<>();
        // Keep the original appendix as an audit source; add relational evidence beside it.
        for (var draft : clauses) result.add(draft);
        for (Table table : tables) {
            for (Row row : table.rows()) {
                String text = "【原PDF第" + table.pageNumber() + "页；人工复核表格转写】\n"
                        + table.title() + "\n地区：" + row.region() + "；人员职级：" + row.level()
                        + "；住宿费上限：" + row.amount() + row.unit() + "。\n备注：" + table.notes();
                result.add(new TextChunkerService.ChunkDraft(result.size() + 1, table.pageNumber(),
                        document.getOriginalFilename() + " · " + table.title() + " · "
                                + row.region() + " · " + row.level(), text, sha256(text.getBytes(StandardCharsets.UTF_8))));
            }
        }
        return result;
    }

    static String versionFingerprint() { return sha256(SOURCE); }

    private static byte[] readSource() {
        try (var input = ReviewedTableEvidence.class.getResourceAsStream("/reviewed-tables.json")) {
            if (input == null) throw new IllegalStateException("缺少已复核表格注册表");
            return input.readAllBytes();
        } catch (IOException e) { throw new IllegalStateException("无法读取已复核表格", e); }
    }

    private static Registry parseSource() {
        try {
            Registry registry = new ObjectMapper().readValue(SOURCE, Registry.class);
            if (registry.tables() == null) throw new IllegalArgumentException("缺少 tables");
            for (Table table : registry.tables()) {
                if (table.fileHash() == null || !table.fileHash().matches("[a-f0-9]{64}")
                        || table.pageNumber() < 1 || table.title() == null || table.title().isBlank()
                        || !"manual_visual_checked".equals(table.verification())
                        || table.rows() == null || table.rows().isEmpty() || table.notes() == null) {
                    throw new IllegalArgumentException("表格必须绑定原件哈希、页码及人工复核状态");
                }
                for (Row row : table.rows()) {
                    if (row.region() == null || row.region().isBlank() || row.level() == null
                            || row.level().isBlank() || row.amount() <= 0 || row.unit() == null || row.unit().isBlank())
                        throw new IllegalArgumentException("表格行缺少地区、职级、金额或单位");
                }
            }
            return registry;
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("已复核表格注册表无效", e);
        }
    }

    private static String sha256(byte[] bytes) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    record Registry(List<Table> tables) { }
    record Table(String fileHash, int pageNumber, String title, String sourceUrl,
                 String verification, String notes, List<Row> rows) { }
    record Row(String region, String level, int amount, String unit) { }
}
