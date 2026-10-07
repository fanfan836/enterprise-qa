package com.enterpriseqa.qa;

import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class QaController {

    private final RagQaService ragQaService;

    public QaController(RagQaService ragQaService) {
        this.ragQaService = ragQaService;
    }

    @PostMapping("/{id}/ask")
    public AskResponse ask(
            @PathVariable String id,
            @Valid @RequestBody AskRequest request
    ) {
        return ragQaService.ask(id, request);
    }
}
