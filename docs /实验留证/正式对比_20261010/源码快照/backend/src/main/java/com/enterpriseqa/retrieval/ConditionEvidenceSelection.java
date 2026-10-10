package com.enterpriseqa.retrieval;

import com.enterpriseqa.document.repository.ChunkRepository.VectorSearchHit;
import java.util.ArrayList;
import java.util.List;

/** For execution-intent queries, reserve one slot for the strongest lexical execution clause. */
final class ConditionEvidenceSelection {
    static List<VectorSearchHit> select(List<VectorSearchHit> fused, List<VectorSearchHit> lexical, int topK) {
        if (fused.isEmpty() || lexical.isEmpty()) return fused;
        var anchor = lexical.get(0);
        // Do not elevate an unrelated document or invent a condition absent from the source.
        if (!anchor.documentId().equals(fused.get(0).documentId()) || !anchor.text().contains("实施细则")) return fused;
        List<VectorSearchHit> result = new ArrayList<>();
        result.add(anchor);
        for (var hit : fused) {
            if (result.size() >= topK) break;
            if (!hit.chunkId().equals(anchor.chunkId())) result.add(hit);
        }
        return List.copyOf(result);
    }
}
