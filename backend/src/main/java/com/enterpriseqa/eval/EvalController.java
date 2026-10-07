package com.enterpriseqa.eval;

import com.enterpriseqa.eval.dto.EvalBatchRequest;
import com.enterpriseqa.eval.dto.EvalBatchResponse;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/eval")
public class EvalController {

    private final EvalBatchService evalBatchService;
    private final SealedTestSetLoader testSetLoader;
    private final KnowledgeBaseAccessService accessService;

    public EvalController(
            EvalBatchService evalBatchService,
            SealedTestSetLoader testSetLoader,
            KnowledgeBaseAccessService accessService
    ) {
        this.evalBatchService = evalBatchService;
        this.testSetLoader = testSetLoader;
        this.accessService = accessService;
    }

    @GetMapping("/sealed-test-set")
    public Map<String, Object> describeTestSet() {
        accessService.requireAdmin();
        var loaded = testSetLoader.load();
        return Map.of(
                "version", loaded.version(),
                "documentId", loaded.documentId(),
                "caseCount", loaded.cases().size(),
                "cases", loaded.cases().stream()
                        .map(c -> Map.of(
                                "id", c.id(),
                                "category", c.category(),
                                "question", c.question()
                        ))
                        .toList()
        );
    }

    @PostMapping("/run")
    public EvalBatchResponse run(@RequestBody(required = false) EvalBatchRequest request) {
        accessService.requireAdmin();
        EvalBatchRequest effective = request == null ? new EvalBatchRequest(null, null) : request;
        return evalBatchService.runSealedSet(effective);
    }
}
