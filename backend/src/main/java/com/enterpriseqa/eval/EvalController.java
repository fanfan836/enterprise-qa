package com.enterpriseqa.eval;

import com.enterpriseqa.eval.dto.EvalBatchRequest;
import com.enterpriseqa.eval.dto.EvalBatchResponse;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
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
        return describe("sealed-v1");
    }

    @GetMapping("/test-sets/{setId}")
    public Map<String, Object> describe(@PathVariable String setId) {
        accessService.requireAdmin();
        var loaded = testSetLoader.load(setId);
        return Map.of(
                "version", loaded.version(),
                "documentId", loaded.documentId(),
                "caseCount", loaded.cases().size(),
                "split", loaded.split(),
                "description", loaded.description(),
                "cases", loaded.cases()
        );
    }

    @PostMapping("/run")
    public EvalBatchResponse run(@Valid @RequestBody(required = false) EvalBatchRequest request) {
        accessService.requireAdmin();
        EvalBatchRequest effective = request == null ? new EvalBatchRequest(null, null) : request;
        return evalBatchService.runSealedSet(effective);
    }
}
