package com.enterpriseqa.retrieval;

import com.enterpriseqa.document.repository.ChunkRepository.VectorSearchHit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keep up to two representations of a reviewed table before considering other evidence. */
final class TableEvidenceDiversity {
    static List<VectorSearchHit> select(List<VectorSearchHit> ranked, int topK) {
        Set<String> tablePages = new HashSet<>();
        for (var hit : ranked) {
            if (hit.text().contains("人工复核表格转写")) tablePages.add(key(hit));
        }
        var counts = new HashMap<String, Integer>();
        List<VectorSearchHit> selected = new ArrayList<>(), deferred = new ArrayList<>();
        for (var hit : ranked) {
            String family = key(hit);
            // Only reviewed-table pages are capped. Other clauses on the same page stay eligible.
            boolean table = tablePages.contains(family)
                    && (hit.text().contains("人工复核表格转写") || hit.text().matches("(?s).*附件\\s*[0-9一二三四五六七八九十]+.*"));
            if (table && counts.getOrDefault(family, 0) >= 2) deferred.add(hit);
            else {
                selected.add(hit);
                if (table) counts.merge(family, 1, Integer::sum);
            }
            if (selected.size() == topK) return List.copyOf(selected);
        }
        // Sparse recall must not discard relevant rows merely to satisfy the cap.
        for (var hit : deferred) {
            if (selected.size() == topK) break;
            selected.add(hit);
        }
        return List.copyOf(selected);
    }

    private static String key(VectorSearchHit hit) { return hit.documentId() + ":" + hit.pageNumber(); }
}
