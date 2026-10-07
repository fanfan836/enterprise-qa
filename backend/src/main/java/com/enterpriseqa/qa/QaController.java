package com.enterpriseqa.qa;

import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.qa.history.QaHistoryService;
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
    private final QaHistoryService qaHistoryService;

    public QaController(RagQaService ragQaService, QaHistoryService qaHistoryService) {
        this.ragQaService = ragQaService;
        this.qaHistoryService = qaHistoryService;
    }

    @PostMapping("/{id}/ask")
    public AskResponse ask(
            @PathVariable String id,
            @Valid @RequestBody AskRequest request
    ) {
        var context = qaHistoryService.loadConversationContext(request.sessionId(), id);
        AskResponse response = ragQaService.ask(id, request, context);
        return qaHistoryService.recordExchange(id, request, response);
    }
}
