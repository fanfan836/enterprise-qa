import com.enterpriseqa.config.OllamaProperties;
import com.enterpriseqa.embedding.OllamaEmbeddingService;
import com.enterpriseqa.retrieval.Bm25Scorer;
import com.enterpriseqa.retrieval.ChineseTokenizer;
import com.enterpriseqa.retrieval.RrfFusion;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.*;

/** Read-only ranking diagnosis from an archived chunk snapshot; no app/database mutations. */
public class RetrievalRankingDiagnostic {
    public static void main(String[] args) throws Exception {
        if (args.length != 3) throw new IllegalArgumentException("snapshot.json question output.json");
        var mapper = new ObjectMapper();
        var root = mapper.readTree(Path.of(args[0]).toFile());
        List<Map<String, Object>> chunks = new ArrayList<>();
        for (var document : root) for (var chunk : document.get("chunks")) {
            chunks.add(Map.of("id", chunk.get("id").asText(), "documentId", document.get("after").get("id").asText(),
                    "page", chunk.get("pageNumber").asInt(), "title", chunk.get("title").asText(), "text", chunk.get("text").asText()));
        }
        var settings = new OllamaProperties();
        var embeddings = new OllamaEmbeddingService(settings);
        float[] query = embeddings.embedAll(List.of(args[1])).get(0);
        List<float[]> vectors = new ArrayList<>();
        for (int start = 0; start < chunks.size(); start += 32) {
            int end = Math.min(start + 32, chunks.size());
            vectors.addAll(embeddings.embedAll(chunks.subList(start, end).stream().map(c -> c.get("text").toString()).toList()));
        }
        Map<String, Double> distances = new HashMap<>();
        for (int i = 0; i < chunks.size(); i++) distances.put(chunks.get(i).get("id").toString(), cosineDistance(query, vectors.get(i)));
        var lexicalDocuments = chunks.stream().map(c -> new Bm25Scorer.Document(c.get("id").toString(),
                ChineseTokenizer.tokenize(c.get("title") + " " + c.get("text")))).toList();
        var tokens = ChineseTokenizer.tokenize(args[1]);
        var scores = Bm25Scorer.score(lexicalDocuments, tokens);
        List<String> vector = distances.keySet().stream().sorted(Comparator.comparingDouble(distances::get)).toList();
        List<String> lexical = scores.keySet().stream().sorted(Comparator.<String>comparingDouble(scores::get).reversed()).toList();
        var shortlist = RrfFusion.fuse(List.of(vector.subList(0, Math.min(15,vector.size())),
                lexical.subList(0, Math.min(15,lexical.size()))),60,30);
        var full = RrfFusion.fuse(List.of(vector, lexical),60,chunks.size());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (var chunk : chunks) {
            var id = chunk.get("id").toString();
            var row = new LinkedHashMap<String, Object>(chunk);
            row.put("vector_rank", vector.indexOf(id)+1); row.put("vector_distance", distances.get(id));
            row.put("bm25_rank", lexical.contains(id) ? lexical.indexOf(id)+1 : null); row.put("bm25_score", scores.getOrDefault(id,0.0));
            row.put("rrf_full_rank", rank(full,id)); row.put("rrf_15_per_route_rank", rank(shortlist,id));
            var terms = new HashSet<>(ChineseTokenizer.tokenize(chunk.get("title") + " " + chunk.get("text")));
            row.put("query_terms_matched", tokens.stream().filter(terms::contains).distinct().toList());
            rows.add(row);
        }
        mapper.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), Map.of(
                "kind","read_only_development_diagnosis_recomputed_embeddings_not_stored_vectors",
                "question",args[1],"query_tokens",tokens,"model",settings.getEmbeddingModel(),"rows",rows));
        for (var row : rows) if (row.get("text").toString().contains("第三十条")) System.out.println(mapper.writeValueAsString(row));
    }
    private static Integer rank(List<RrfFusion.FusedHit<String>> rows,String id) {
        for (int i=0;i<rows.size();i++) if (rows.get(i).item().equals(id)) return i+1;
        return null;
    }
    private static double cosineDistance(float[] a,float[] b) {
        double dot=0,aa=0,bb=0;
        for (int i=0;i<a.length;i++) { dot+=(double)a[i]*b[i];aa+=(double)a[i]*a[i];bb+=(double)b[i]*b[i]; }
        return 1-dot/Math.sqrt(aa*bb);
    }
}
