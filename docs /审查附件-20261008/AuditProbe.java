import com.enterpriseqa.config.*;
import com.enterpriseqa.qa.*;
import com.enterpriseqa.qa.history.*;
import com.enterpriseqa.qa.dto.*;
import com.enterpriseqa.knowledge.*;
import com.enterpriseqa.document.repository.*;
import com.enterpriseqa.document.model.*;
import com.enterpriseqa.embedding.*;
import com.enterpriseqa.retrieval.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import java.time.Instant;

/** Read-only, isolated probes: no database or model calls. */
class AuditProbe {
  public static void main(String[] args) throws Exception {
    var rag = new RagQaService(null, null, null, null, null, null, null, null, null);
    var finalizeAnswer = RagQaService.class.getDeclaredMethod("finalizeStructuredAnswer", String.class, int.class);
    finalizeAnswer.setAccessible(true);
    String invalid = (String) finalizeAnswer.invoke(rag,
      "{\"answer\":\"报销应在999个工作日内办理。[99]\",\"cite\":1}", 3);
    var acceptable = RagQaService.class.getDeclaredMethod("isAcceptableUserAnswer", String.class);
    acceptable.setAccessible(true);
    System.out.println("Invalid citation accepted: " + acceptable.invoke(rag, invalid) + "; answer=" + invalid);

    var now = Instant.now();
    var session = new QaHistoryRepository.QaSessionRow("s", "employee", "__ALL__", "audit", now, now);
    var message = new QaHistoryRepository.QaMessageRow("m", "s", "question", "REVOKED_CONTENT", true,
      "ANSWERED", "__ALL__", "chat", "embed", null, null, 0, 0, 0, 0, 0, List.of(), List.of(), now);
    var repository = new QaHistoryRepository(null, new ObjectMapper()) {
      public Optional<QaSessionRow> findSessionForUser(String id, String user) { return Optional.of(session); }
      public List<QaMessageRow> listMessages(String id) { return List.of(message); }
      public Optional<QaMessageRow> findMessage(String id, String msg) { return Optional.of(message); }
    };
    var access = new KnowledgeBaseAccessService(null, null) {
      public String currentUsername() { return "employee"; }
      public HistoricalContentAccess evaluateHistoricalContentAccess(DocumentRecord record) {
        return HistoricalContentAccess.deny("revoked");
      }
    };
    var history = new QaHistoryService(repository, access, null, new AppRagProperties());
    var detail = history.getMyMessage("s", "m");
    System.out.println("All-scope history bypass: restricted=" + detail.accessRestricted() + "; answer=" + detail.answer());
    System.out.println("History fed into new prompt: " + history.loadConversationContext("s", "__ALL__"));

    var chunks = new InMemoryChunkRepository();
    for (int i = 0; i < 21; i++) seed(chunks, "denied-"+i, List.of(1f, 0f));
    seed(chunks, "allowed", List.of(0.8f, 0.6f));
    var embed = new OllamaEmbeddingService(new OllamaProperties()) {
      public List<float[]> embedAll(List<String> inputs) { return List.of(new float[]{1f, 0f}); }
    };
    var properties = new AppRagProperties(); properties.setRetrievalMode(RetrievalMode.VECTOR);
    var retrieval = new ChunkRetrievalService(chunks, embed, properties);
    System.out.println("Global vector retrieval after permission filtering: " + retrieval.retrieveAcrossDocuments("query", 5, Set.of("allowed")).hits().size());
    System.out.println("Same accessible document queried directly: " + retrieval.retrieveInDocument("allowed", "query", 5).hits().size());
  }
  static void seed(InMemoryChunkRepository repo, String doc, List<Float> embedding) {
    repo.insertPending(doc, "v1", List.of(new TextChunk(doc+"-chunk", doc, "policy.pdf", "v1", 1, 1,
      "条款", "条款正文", "hash-"+doc, embedding, false)));
    repo.activateVersion(doc, "v1");
  }
}
