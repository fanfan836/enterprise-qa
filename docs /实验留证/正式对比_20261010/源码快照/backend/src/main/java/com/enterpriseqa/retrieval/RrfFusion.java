package com.enterpriseqa.retrieval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reciprocal Rank Fusion：合并多路检索排名，不直接相加不同量纲的原始分数。
 */
public final class RrfFusion {

    private RrfFusion() {
    }

    public static <T> List<FusedHit<T>> fuse(List<List<T>> rankedLists, int rrfK, int topK) {
        if (rankedLists.isEmpty() || topK <= 0) {
            return List.of();
        }
        Map<T, Double> scores = new LinkedHashMap<>();
        Map<T, Integer> bestRank = new LinkedHashMap<>();

        for (List<T> ranked : rankedLists) {
            for (int i = 0; i < ranked.size(); i++) {
                T item = ranked.get(i);
                int rank = i + 1;
                double contribution = 1.0 / (rrfK + rank);
                scores.merge(item, contribution, Double::sum);
                bestRank.merge(item, rank, Math::min);
            }
        }

        List<FusedHit<T>> fused = new ArrayList<>(scores.size());
        for (Map.Entry<T, Double> entry : scores.entrySet()) {
            fused.add(new FusedHit<>(entry.getKey(), entry.getValue(), bestRank.get(entry.getKey())));
        }
        fused.sort(Comparator
                .comparingDouble(FusedHit<T>::score).reversed()
                .thenComparingInt(FusedHit::bestRank));
        if (fused.size() <= topK) {
            return fused;
        }
        return fused.subList(0, topK);
    }

    public record FusedHit<T>(T item, double score, int bestRank) {
    }
}
