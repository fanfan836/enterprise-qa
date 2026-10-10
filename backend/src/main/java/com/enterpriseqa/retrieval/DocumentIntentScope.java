package com.enterpriseqa.retrieval;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** Narrow only an unambiguous, explicitly named policy inside the already authorized scope. */
public final class DocumentIntentScope {
    private static final Pattern NAME = Pattern.compile("([\\p{IsHan}]{2,12}?)(制度|办法|规定|手册)");
    private static final Set<String> GENERIC = Set.of("公司", "企业", "员工", "相关", "内部", "各项", "这些",
            "怎么", "如何", "怎样", "什么", "哪些");
    private DocumentIntentScope() { }

    public static Set<String> resolve(String query, Map<String, String> allowedNames) {
        Set<String> original = Set.copyOf(allowedNames.keySet());
        if (query == null || query.isBlank()) return original;
        var matcher = NAME.matcher(query);
        Set<String> topics = new LinkedHashSet<>();
        while (matcher.find()) {
            String topic = matcher.group(1)
                    .replaceAll("^.*(?:是否适用|适用|关于|依据|按照)", "")
                    .replaceAll("^(?:(?:请问|根据|这份|这个|该|本|此|和))+", "")
                    .replace("管理", "");
            if (topic.length() >= 2 && !GENERIC.contains(topic)) topics.add(topic);
        }
        // Comparisons, generic questions, unknown names and multiple versions retain their scope.
        if (topics.size() != 1) return original;
        String topic = topics.iterator().next();
        Set<String> matches = new LinkedHashSet<>();
        for (var entry : allowedNames.entrySet()) {
            if (entry.getValue() != null && entry.getValue().replace("管理", "").contains(topic)) matches.add(entry.getKey());
        }
        return matches.size() == 1 ? Set.copyOf(matches) : original;
    }
}
