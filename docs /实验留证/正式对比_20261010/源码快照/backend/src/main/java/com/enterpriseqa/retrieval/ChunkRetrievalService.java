package com.enterpriseqa.retrieval;

import com.enterpriseqa.config.AppRagProperties;
import com.enterpriseqa.document.model.TextChunk;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ChunkRetrievalService {

    private final ChunkRepository chunkRepository;
    private final OllamaEmbeddingService embeddingService;
    private final AppRagProperties ragProperties;

    public ChunkRetrievalService(
            ChunkRepository chunkRepository,
            OllamaEmbeddingService embeddingService,
            AppRagProperties ragProperties
    ) {
        this.chunkRepository = chunkRepository;
        this.embeddingService = embeddingService;
        this.ragProperties = ragProperties;
    }

    public RetrievalResult retrieveInDocument(String documentId, String query, int topK) {
        return retrieveInDocument(documentId, query, topK, ragProperties.getRetrievalMode());
    }

    public RetrievalResult retrieveInDocument(String documentId, String query, int topK, RetrievalMode mode) {
        if (documentId == null || documentId.isBlank()) {
            return new RetrievalResult(mode, List.of());
        }
        String retrievalQuery = ConditionQueryExpansion.expand(query, ragProperties.isConditionQueryExpansionEnabled());
        return retrieve(
                retrievalQuery,
                topK,
                mode,
                () -> chunkRepository.searchSimilarInDocument(documentId, embed(retrievalQuery), candidatePool(topK)),
                () -> bm25Hits(chunkRepository.findActiveByDocumentId(documentId), retrievalQuery, candidatePool(topK))
        );
    }

    public RetrievalResult retrieveAcrossDocuments(String query, int topK, Set<String> allowedDocumentIds) {
        Set<String> scope = allowedDocumentIds == null ? Set.of() : allowedDocumentIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        if (scope.isEmpty()) {
            return new RetrievalResult(ragProperties.getRetrievalMode(), List.of());
        }
        String retrievalQuery = ConditionQueryExpansion.expand(query, ragProperties.isConditionQueryExpansionEnabled());
        return retrieve(
                retrievalQuery,
                topK,
                ragProperties.getRetrievalMode(),
                () -> chunkRepository.searchSimilarInDocuments(scope, embed(retrievalQuery), candidatePool(topK)),
                () -> bm25Hits(
                        chunkRepository.findActiveByDocumentIds(scope),
                        retrievalQuery,
                        candidatePool(topK)
                )
        );
    }

    private RetrievalResult retrieve(
            String query,
            int topK,
            RetrievalMode mode,
            java.util.function.Supplier<List<ChunkRepository.VectorSearchHit>> vectorSupplier,
            java.util.function.Supplier<List<ChunkRepository.VectorSearchHit>> bm25Supplier
    ) {
        int limit = Math.max(1, Math.min(topK, 10));
        int poolLimit = ragProperties.isTableDiversityEnabled() ? candidatePool(limit) : limit;
        return switch (mode) {
            case VECTOR -> {
                List<ChunkRepository.VectorSearchHit> hits = selectCandidates(filterVectorByDistance(vectorSupplier.get(), poolLimit), limit);
                yield new RetrievalResult(mode, hits);
            }
            case BM25 -> new RetrievalResult(mode, selectCandidates(bm25Supplier.get().stream().limit(poolLimit).toList(), limit));
            case HYBRID -> {
                List<ChunkRepository.VectorSearchHit> vectorHits = vectorSupplier.get();
                List<ChunkRepository.VectorSearchHit> bm25Hits = bm25Supplier.get();
                List<ChunkRepository.VectorSearchHit> fused = fuseHits(vectorHits, bm25Hits, poolLimit);
                if (fused.isEmpty()) {
                    fused = filterVectorByDistance(vectorHits, poolLimit);
                }
                List<ChunkRepository.VectorSearchHit> selected = selectCandidates(fused, limit);
                if (ragProperties.isConditionEvidenceAnchorEnabled() && ragProperties.isConditionQueryExpansionEnabled()
                        && ConditionQueryExpansion.hasUpperLimitExecutionIntent(query)) {
                    selected = ConditionEvidenceSelection.select(selected, bm25Hits, limit);
                }
                yield new RetrievalResult(mode, selected);
            }
        };
    }

    private List<ChunkRepository.VectorSearchHit> selectCandidates(List<ChunkRepository.VectorSearchHit> ranked, int limit) {
        return ragProperties.isTableDiversityEnabled() ? TableEvidenceDiversity.select(ranked, limit)
                : ranked.stream().limit(limit).toList();
    }

    private List<ChunkRepository.VectorSearchHit> fuseHits(
            List<ChunkRepository.VectorSearchHit> vectorHits,
            List<ChunkRepository.VectorSearchHit> bm25Hits,
            int topK
    ) {
        Map<String, ChunkRepository.VectorSearchHit> byId = vectorHits.stream()
                .collect(Collectors.toMap(ChunkRepository.VectorSearchHit::chunkId, hit -> hit, (a, b) -> a));
        for (ChunkRepository.VectorSearchHit hit : bm25Hits) {
            byId.putIfAbsent(hit.chunkId(), hit);
        }

        List<List<String>> rankedLists = List.of(
                vectorHits.stream().map(ChunkRepository.VectorSearchHit::chunkId).toList(),
                bm25Hits.stream().map(ChunkRepository.VectorSearchHit::chunkId).toList()
        );
        List<RrfFusion.FusedHit<String>> fused = RrfFusion.fuse(rankedLists, ragProperties.getRrfK(), topK);

        List<ChunkRepository.VectorSearchHit> results = new ArrayList<>(fused.size());
        for (RrfFusion.FusedHit<String> item : fused) {
            ChunkRepository.VectorSearchHit hit = byId.get(item.item());
            if (hit != null) {
                results.add(withFusionDistance(hit, item.score()));
            }
        }
        return results;
    }

    private List<ChunkRepository.VectorSearchHit> filterVectorByDistance(
            List<ChunkRepository.VectorSearchHit> hits,
            int topK
    ) {
        return hits.stream()
                .filter(hit -> hit.distance() <= ragProperties.getMaxDistance())
                .limit(topK)
                .toList();
    }

    private List<ChunkRepository.VectorSearchHit> bm25Hits(List<TextChunk> chunks, String query, int topK) {
        List<String> queryTokens = ChineseTokenizer.tokenize(query);
        if (queryTokens.isEmpty() || chunks.isEmpty()) {
            return List.of();
        }

        List<Bm25Scorer.Document> documents = chunks.stream()
                .map(chunk -> new Bm25Scorer.Document(
                        chunk.id(),
                        ChineseTokenizer.tokenize(chunk.title() + " " + chunk.text())
                ))
                .toList();
        Map<String, Double> scores = Bm25Scorer.score(documents, queryTokens);
        if (scores.isEmpty()) {
            return List.of();
        }

        Map<String, TextChunk> chunkById = chunks.stream()
                .collect(Collectors.toMap(TextChunk::id, chunk -> chunk, (a, b) -> a));

        return scores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(topK)
                .map(entry -> toBm25Hit(chunkById.get(entry.getKey()), entry.getValue()))
                .filter(hit -> hit != null)
                .toList();
    }

    private ChunkRepository.VectorSearchHit toBm25Hit(TextChunk chunk, double bm25Score) {
        if (chunk == null) {
            return null;
        }
        double pseudoDistance = 1.0 / (1.0 + bm25Score);
        return new ChunkRepository.VectorSearchHit(
                chunk.id(),
                chunk.documentId(),
                chunk.originalFilename(),
                chunk.chunkIndex(),
                chunk.pageNumber(),
                chunk.title(),
                chunk.text(),
                pseudoDistance
        );
    }

    private ChunkRepository.VectorSearchHit withFusionDistance(
            ChunkRepository.VectorSearchHit hit,
            double rrfScore
    ) {
        return new ChunkRepository.VectorSearchHit(
                hit.chunkId(),
                hit.documentId(),
                hit.originalFilename(),
                hit.chunkIndex(),
                hit.pageNumber(),
                hit.title(),
                hit.text(),
                1.0 / (1.0 + rrfScore)
        );
    }

    private float[] embed(String query) {
        return embeddingService.embedAll(List.of(query)).get(0);
    }

    private int candidatePool(int topK) {
        return Math.max(topK, Math.min(topK * ragProperties.getCandidateMultiplier(), 20));
    }

    public record RetrievalResult(RetrievalMode mode, List<ChunkRepository.VectorSearchHit> hits) {
    }
}
