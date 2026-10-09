package com.enterpriseqa.qa.conversation;

import java.util.List;

public record ConversationTurn(String question, String answer, List<String> sourceDocumentIds) {
    public ConversationTurn(String question, String answer) {
        this(question, answer, List.of());
    }
}
