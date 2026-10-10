package com.enterpriseqa.document.controller;

import com.enterpriseqa.document.dto.ChunkSummaryResponse;
import com.enterpriseqa.document.dto.DocumentDetailResponse;
import com.enterpriseqa.document.dto.DocumentIndexResponse;
import com.enterpriseqa.document.dto.DocumentSummaryResponse;
import com.enterpriseqa.document.dto.IndexRangeRequest;
import com.enterpriseqa.document.dto.PageTextResponse;
import com.enterpriseqa.document.dto.VectorSearchRequest;
import com.enterpriseqa.document.dto.VectorSearchResponse;
import com.enterpriseqa.document.service.DocumentIndexService;
import com.enterpriseqa.document.service.DocumentPublishService;
import com.enterpriseqa.document.service.DocumentService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;
    private final DocumentIndexService documentIndexService;
    private final DocumentPublishService documentPublishService;

    public DocumentController(
            DocumentService documentService,
            DocumentIndexService documentIndexService,
            DocumentPublishService documentPublishService
    ) {
        this.documentService = documentService;
        this.documentIndexService = documentIndexService;
        this.documentPublishService = documentPublishService;
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DocumentDetailResponse upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "knowledgeBaseId", required = false) String knowledgeBaseId
    ) {
        return documentService.upload(file, knowledgeBaseId);
    }

    @GetMapping
    public List<DocumentSummaryResponse> listDocuments() {
        return documentService.listDocuments();
    }

    @GetMapping("/{id}")
    public DocumentDetailResponse getDocument(@PathVariable String id) {
        return documentService.getDocument(id);
    }

    @GetMapping("/{id}/pages/{pageNumber}")
    public PageTextResponse getPageText(
            @PathVariable String id,
            @PathVariable int pageNumber
    ) {
        return documentService.getPageText(id, pageNumber);
    }

    @PutMapping("/{id}/index-range")
    public DocumentDetailResponse updateIndexRange(
            @PathVariable String id,
            @Valid @RequestBody IndexRangeRequest request
    ) {
        return documentService.updateIndexRange(id, request);
    }

    @PostMapping("/{id}/index")
    public DocumentIndexResponse indexDocument(@PathVariable String id,
            @RequestParam(value = "chunkingMode", required = false) String mode) {
        return mode == null ? documentIndexService.indexDocument(id) : documentIndexService.indexDocument(id, mode);
    }

    @GetMapping("/{id}/chunks")
    public List<ChunkSummaryResponse> listChunks(@PathVariable String id) {
        return documentIndexService.listChunks(id);
    }

    @PostMapping("/search")
    public VectorSearchResponse search(@Valid @RequestBody VectorSearchRequest request) {
        return documentIndexService.search(request);
    }

    @PostMapping("/{id}/publish")
    public DocumentDetailResponse publish(@PathVariable String id) {
        return documentPublishService.publish(id);
    }

    @PostMapping("/{id}/unpublish")
    public DocumentDetailResponse unpublish(@PathVariable String id) {
        return documentPublishService.unpublish(id);
    }
}
