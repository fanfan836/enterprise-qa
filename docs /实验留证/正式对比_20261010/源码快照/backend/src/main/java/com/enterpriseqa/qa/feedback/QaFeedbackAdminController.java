package com.enterpriseqa.qa.feedback;

import com.enterpriseqa.qa.feedback.dto.FeedbackDetailResponse;
import com.enterpriseqa.qa.feedback.dto.FeedbackSummaryResponse;
import com.enterpriseqa.qa.feedback.dto.UpdateFeedbackRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/qa/admin/feedbacks")
public class QaFeedbackAdminController {

    private final QaFeedbackService qaFeedbackService;

    public QaFeedbackAdminController(QaFeedbackService qaFeedbackService) {
        this.qaFeedbackService = qaFeedbackService;
    }

    @GetMapping
    public List<FeedbackSummaryResponse> listAll() {
        return qaFeedbackService.listAllForAdmin();
    }

    @GetMapping("/{feedbackId}")
    public FeedbackDetailResponse getOne(@PathVariable String feedbackId) {
        return qaFeedbackService.getForAdmin(feedbackId);
    }

    @PatchMapping("/{feedbackId}")
    public FeedbackDetailResponse update(
            @PathVariable String feedbackId,
            @Valid @RequestBody UpdateFeedbackRequest request
    ) {
        return qaFeedbackService.updateForAdmin(feedbackId, request);
    }
}
