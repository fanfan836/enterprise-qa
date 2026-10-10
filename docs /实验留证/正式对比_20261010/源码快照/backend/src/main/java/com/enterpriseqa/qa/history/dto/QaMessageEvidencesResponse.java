package com.enterpriseqa.qa.history.dto;

import com.enterpriseqa.qa.dto.AskResponse;

import java.util.List;

public record QaMessageEvidencesResponse(
        String messageId,
        String documentId,
        boolean accessRestricted,
        String restrictionReason,
        List<AskResponse.Evidence> candidates,
        List<AskResponse.Evidence> evidences
) {
}
