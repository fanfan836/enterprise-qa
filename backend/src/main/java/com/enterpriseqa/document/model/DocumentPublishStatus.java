package com.enterpriseqa.document.model;

public enum DocumentPublishStatus {
    /** 草稿：可预览与索引，不参与问答与检索 */
    DRAFT,
    /** 已发布：参与问答与检索 */
    PUBLISHED,
    /** 已下架：不再参与问答与检索 */
    UNPUBLISHED
}
