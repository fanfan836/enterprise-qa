package com.enterpriseqa.qa;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.qa.dto.AskRequest;
import com.enterpriseqa.qa.dto.AskResponse;
import com.enterpriseqa.qa.history.QaHistoryService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/documents")
public class QaController {

    private static final long STREAM_TIMEOUT_MS = 180_000L;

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

    @PostMapping(value = "/{id}/ask/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter askStream(
            @PathVariable String id,
            @Valid @RequestBody AskRequest request
    ) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        var context = qaHistoryService.loadConversationContext(request.sessionId(), id);
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(SecurityContextHolder.getContext().getAuthentication());
        CompletableFuture.runAsync(() -> {
            SecurityContext previous = SecurityContextHolder.getContext();
            SecurityContextHolder.setContext(securityContext);
            try {
                AskResponse response = ragQaService.streamAsk(id, request, context, delta -> {
                    try {
                        emitter.send(SseEmitter.event().name("delta").data(delta));
                    } catch (IOException ex) {
                        throw new RuntimeException(ex);
                    }
                });
                AskResponse saved = qaHistoryService.recordExchange(id, request, response);
                emitter.send(SseEmitter.event().name("done").data(saved));
                emitter.complete();
            } catch (Exception ex) {
                try {
                    String message = ex instanceof ApiException api
                            ? api.getMessage()
                            : "流式问答失败";
                    emitter.send(SseEmitter.event().name("error").data(message));
                } catch (IOException ignored) {
                    // client may have disconnected
                }
                emitter.completeWithError(ex);
            } finally {
                SecurityContextHolder.setContext(previous);
            }
        });
        return emitter;
    }
}
