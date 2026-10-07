package com.enterpriseqa.retrieval;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 轻量中文分词：连续 CJK 按双字切分（末段不足两字则保留单字），
 * 英文/数字按词切分。用于 BM25，不依赖外部分词库。
 */
public final class ChineseTokenizer {

    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "([\\p{IsHan}]+)|([A-Za-z0-9]+(?:[._-][A-Za-z0-9]+)*)"
    );

    private ChineseTokenizer() {
    }

    public static List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        Matcher matcher = TOKEN_PATTERN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String cjk = matcher.group(1);
            if (cjk != null) {
                appendCjkTokens(cjk, tokens);
                continue;
            }
            String latin = matcher.group(2);
            if (latin != null && !latin.isBlank()) {
                tokens.add(latin);
            }
        }
        return tokens;
    }

    private static void appendCjkTokens(String cjk, List<String> tokens) {
        if (cjk.length() == 1) {
            tokens.add(cjk);
            return;
        }
        for (int i = 0; i < cjk.length() - 1; i++) {
            tokens.add(cjk.substring(i, i + 2));
        }
        if (cjk.length() % 2 == 1) {
            tokens.add(cjk.substring(cjk.length() - 1));
        }
    }
}
