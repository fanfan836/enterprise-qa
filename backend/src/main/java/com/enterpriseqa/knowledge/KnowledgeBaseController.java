package com.enterpriseqa.knowledge;

import com.enterpriseqa.knowledge.dto.GrantUpdateRequest;
import com.enterpriseqa.knowledge.dto.KnowledgeBaseRequest;
import com.enterpriseqa.knowledge.dto.KnowledgeBaseResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeBaseController {

    private final KnowledgeBaseService knowledgeBaseService;

    public KnowledgeBaseController(KnowledgeBaseService knowledgeBaseService) {
        this.knowledgeBaseService = knowledgeBaseService;
    }

    @GetMapping
    public List<KnowledgeBaseResponse> listAll() {
        return knowledgeBaseService.listAllForAdmin();
    }

    @GetMapping("/accessible")
    public List<KnowledgeBaseResponse> listAccessible() {
        return knowledgeBaseService.listAccessible();
    }

    @PostMapping
    public KnowledgeBaseResponse create(@Valid @RequestBody KnowledgeBaseRequest request) {
        return knowledgeBaseService.create(request);
    }

    @PutMapping("/{id}")
    public KnowledgeBaseResponse update(@PathVariable String id, @Valid @RequestBody KnowledgeBaseRequest request) {
        return knowledgeBaseService.update(id, request);
    }

    @GetMapping("/{id}/grants")
    public List<String> listGrants(@PathVariable String id) {
        return knowledgeBaseService.listGrants(id);
    }

    @PutMapping("/{id}/grants")
    public List<String> updateGrants(@PathVariable String id, @RequestBody GrantUpdateRequest request) {
        return knowledgeBaseService.updateGrants(id, request);
    }
}
