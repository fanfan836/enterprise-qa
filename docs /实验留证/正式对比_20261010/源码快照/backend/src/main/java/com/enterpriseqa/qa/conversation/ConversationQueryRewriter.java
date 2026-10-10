package com.enterpriseqa.qa.conversation;

import com.enterpriseqa.chat.OllamaChatService;
import com.enterpriseqa.config.AppRagProperties;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ConversationQueryRewriter {

    private static final String REWRITE_SYSTEM = """
            你是企业制度问答的检索查询改写助手。
            根据对话历史，将用户的最新追问改写为可独立检索的完整问题。
            要求：保留原意；补全指代（如“那”“这个”“上述”所指内容）；只输出一行改写后的问题，不要解释。
            """;

    private final OllamaChatService chatService;
    private final AppRagProperties ragProperties;

    public ConversationQueryRewriter(OllamaChatService chatService, AppRagProperties ragProperties) {
        this.chatService = chatService;
        this.ragProperties = ragProperties;
    }

    public String rewriteForRetrieval(String question, List<ConversationTurn> history) {
        if (!ragProperties.isMultiTurnEnabled() || history.isEmpty()) {
            return question;
        }
        StringBuilder dialog = new StringBuilder();
        for (ConversationTurn turn : history) {
            dialog.append("用户：").append(turn.question()).append('\n');
            dialog.append("助手：").append(truncate(turn.answer(), 400)).append("\n\n");
        }
        String prompt = """
                对话历史：
                %s
                最新追问：%s
                """.formatted(dialog.toString().strip(), question);
        String rewritten = chatService.chatOnce(REWRITE_SYSTEM, prompt).strip();
        return rewritten.isEmpty() ? question : rewritten;
    }

    private static String truncate(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        String cleaned = text.strip();
        if (cleaned.length() <= maxLen) {
            return cleaned;
        }
        return cleaned.substring(0, maxLen - 1) + "…";
    }
}
