package com.enterpriseqa.qa;

/** 会话范围保留旧全库标识，新工作区问答绑定一个知识库。 */
public final class QaScope {

    public static final String ALL_ACCESSIBLE_DOCUMENTS = "__ALL__";
    private static final String KNOWLEDGE_BASE_PREFIX = "__KB__:";

    private QaScope() {
    }

    public static boolean isAllAccessibleDocuments(String documentId) {
        return ALL_ACCESSIBLE_DOCUMENTS.equals(documentId);
    }

    public static String forKnowledgeBase(String knowledgeBaseId) {
        if (knowledgeBaseId == null || knowledgeBaseId.isBlank()) {
            throw new IllegalArgumentException("知识库 ID 不能为空");
        }
        return KNOWLEDGE_BASE_PREFIX + knowledgeBaseId.strip();
    }

    public static boolean isKnowledgeBaseScope(String scopeId) {
        return scopeId != null && scopeId.startsWith(KNOWLEDGE_BASE_PREFIX)
                && scopeId.length() > KNOWLEDGE_BASE_PREFIX.length();
    }

    public static String knowledgeBaseId(String scopeId) {
        if (!isKnowledgeBaseScope(scopeId)) throw new IllegalArgumentException("不是知识库范围");
        return scopeId.substring(KNOWLEDGE_BASE_PREFIX.length());
    }

    public static boolean isMultiDocumentScope(String scopeId) {
        return isAllAccessibleDocuments(scopeId) || isKnowledgeBaseScope(scopeId);
    }
}
