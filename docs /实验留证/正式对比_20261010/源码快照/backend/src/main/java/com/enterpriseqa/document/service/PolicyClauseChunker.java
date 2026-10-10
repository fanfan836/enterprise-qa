package com.enterpriseqa.document.service;

import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentRecord;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;

/** Optional clause-aware index: retain article boundaries and explicit PDF page anchors. */
final class PolicyClauseChunker {
    private static final Pattern ARTICLE = Pattern.compile("^第\\s*[一二三四五六七八九十百零〇0-9]+\\s*条");
    private static final Pattern SECTION = Pattern.compile("^第\\s*[一二三四五六七八九十百0-9]+\\s*章|^附件\\s*[一二三四五六七八九十0-9]*$");
    private static final Pattern COUNTER = Pattern.compile("^\\d+\\s*/\\s*\\d+$");

    static List<TextChunkerService.ChunkDraft> chunk(DocumentRecord record, int chunkSize) {
        List<TextChunkerService.ChunkDraft> output = new ArrayList<>();
        List<Line> block = new ArrayList<>();
        String label = "";
        for (DocumentPage page : record.getPages()) {
            if (!page.hasText() || page.pageNumber() < record.getIndexStartPage()
                    || page.pageNumber() > record.getIndexEndPage()) continue;
            // Unstructured content and appendices remain page-local; articles may continue.
            if (label.isEmpty()) flush(record, output, block, label, chunkSize);
            for (String raw : page.text().split("\\R")) {
                String line = raw.strip();
                if (line.isEmpty() || COUNTER.matcher(line).matches()) continue;
                var article = ARTICLE.matcher(line);
                if (article.find()) {
                    flush(record, output, block, label, chunkSize);
                    label = article.group().replaceAll("\\s", "");
                } else if (SECTION.matcher(line).find()) {
                    flush(record, output, block, label, chunkSize);
                    label = "";
                }
                block.add(new Line(page.pageNumber(), line));
            }
        }
        flush(record, output, block, label, chunkSize);
        return output;
    }

    private static void flush(DocumentRecord record, List<TextChunkerService.ChunkDraft> output,
                              List<Line> block, String label, int size) {
        if (block.isEmpty()) return;
        // Split oversized articles without discarding the article label or page mapping.
        StringBuilder text = new StringBuilder();
        int start = -1, end = -1, previousPage = -1;
        int bodyLimit = Math.max(80, size);
        for (Line line : block) {
            for (int offset = 0; offset < line.text().length(); offset += bodyLimit) {
                String part = line.text().substring(offset, Math.min(offset + bodyLimit, line.text().length()));
                if (!text.isEmpty() && text.length() + part.length() > bodyLimit) {
                    add(record, output, text.toString(), label, start, end);
                    text.setLength(0); start = -1; previousPage = -1;
                }
                if (start == -1) start = line.page();
                end = line.page();
                if (line.page() != previousPage) {
                    text.append("【原PDF第").append(line.page()).append("页】\n");
                    previousPage = line.page();
                }
                text.append(part).append('\n');
            }
        }
        if (!text.isEmpty()) add(record, output, text.toString(), label, start, end);
        block.clear();
    }

    private static void add(DocumentRecord record, List<TextChunkerService.ChunkDraft> output,
                            String body, String label, int start, int end) {
        String span = start == end ? "第" + start + "页" : "第" + start + "–" + end + "页";
        String title = record.getOriginalFilename() + " · " + label + " · " + span;
        String text = (label.isEmpty() ? "" : "【" + label + "】\n") + body.strip();
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
            output.add(new TextChunkerService.ChunkDraft(output.size() + 1, start, title, text, hash));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Line(int page, String text) { }
}
