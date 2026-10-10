package com.enterpriseqa.qa.history;

import com.enterpriseqa.qa.history.dto.QaMessageDetail;
import com.enterpriseqa.qa.history.dto.QaMessageEvidencesResponse;
import com.enterpriseqa.qa.history.dto.QaSessionDetail;
import com.enterpriseqa.qa.history.dto.QaSessionSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/qa/sessions")
public class QaHistoryController {

    private final QaHistoryService qaHistoryService;

    public QaHistoryController(QaHistoryService qaHistoryService) {
        this.qaHistoryService = qaHistoryService;
    }

    @GetMapping
    public List<QaSessionSummary> listSessions() {
        return qaHistoryService.listMySessions();
    }

    @GetMapping("/{sessionId}")
    public QaSessionDetail getSession(@PathVariable String sessionId) {
        return qaHistoryService.getMySession(sessionId);
    }

    @GetMapping("/{sessionId}/messages/{messageId}")
    public QaMessageDetail getMessage(
            @PathVariable String sessionId,
            @PathVariable String messageId
    ) {
        return qaHistoryService.getMyMessage(sessionId, messageId);
    }

    @GetMapping("/{sessionId}/messages/{messageId}/evidences")
    public QaMessageEvidencesResponse getMessageEvidences(
            @PathVariable String sessionId,
            @PathVariable String messageId
    ) {
        return qaHistoryService.getMyMessageEvidences(sessionId, messageId);
    }
}
