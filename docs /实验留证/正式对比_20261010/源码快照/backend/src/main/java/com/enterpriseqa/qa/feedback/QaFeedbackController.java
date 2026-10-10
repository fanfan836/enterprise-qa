package com.enterpriseqa.qa.feedback;

import com.enterpriseqa.qa.feedback.dto.CreateFeedbackRequest;
import com.enterpriseqa.qa.feedback.dto.FeedbackDetailResponse;
import com.enterpriseqa.qa.feedback.dto.FeedbackSummaryResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/qa/feedbacks")
public class QaFeedbackController {

    private final QaFeedbackService qaFeedbackService;

    public QaFeedbackController(QaFeedbackService qaFeedbackService) {
        this.qaFeedbackService = qaFeedbackService;
    }

    @PostMapping
    public FeedbackSummaryResponse create(@Valid @RequestBody CreateFeedbackRequest request) {
        return qaFeedbackService.create(request);
    }

    @GetMapping
    public List<FeedbackSummaryResponse> listMine() {
        return qaFeedbackService.listMine();
    }

    @GetMapping("/{feedbackId}")
    public FeedbackDetailResponse getMine(@PathVariable String feedbackId) {
        return qaFeedbackService.getMine(feedbackId);
    }
}
