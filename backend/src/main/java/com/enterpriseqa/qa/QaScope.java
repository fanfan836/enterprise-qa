package com.enterpriseqa.qa;

/** 会话与问答范围：检索用户可访问的全部已发布资料，而非单一文档。 */
public final class QaScope {

    public static final String ALL_ACCESSIBLE_DOCUMENTS = "__ALL__";

    private QaScope() {
    }

    public static boolean isAllAccessibleDocuments(String documentId) {
        return ALL_ACCESSIBLE_DOCUMENTS.equals(documentId);
    }
}
