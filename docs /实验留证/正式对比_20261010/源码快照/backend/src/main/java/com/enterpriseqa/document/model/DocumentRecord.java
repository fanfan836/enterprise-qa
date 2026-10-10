package com.enterpriseqa.document.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class DocumentRecord {

    private String id;
    private String knowledgeBaseId;
    private String originalFilename;
    private String storageFilename;
    private String fileHash;
    private long fileSizeBytes;
    private DocumentParseStatus parseStatus;
    private String parseMessage;
    private int totalPages;
    private List<DocumentPage> pages = new ArrayList<>();
    private Integer indexStartPage;
    private Integer indexEndPage;
    private DocumentIndexStatus indexStatus = DocumentIndexStatus.NOT_INDEXED;
    private String indexMessage;
    private String indexVersionKey;
    private String chunkingMode;
    private int chunkCount;
    private String embeddingModel;
    private Integer embeddingDimensions;
    private Instant indexedAt;
    private DocumentPublishStatus publishStatus = DocumentPublishStatus.DRAFT;
    private Instant publishedAt;
    private String publishedBy;
    private Instant unpublishedAt;
    private Instant uploadedAt;
    private Instant parsedAt;

    public String getId() {
        return id;
    }

    public String getChunkingMode() { return chunkingMode; }

    public void setChunkingMode(String chunkingMode) { this.chunkingMode = chunkingMode; }

    public void setId(String id) {
        this.id = id;
    }

    public String getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    public void setKnowledgeBaseId(String knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public void setOriginalFilename(String originalFilename) {
        this.originalFilename = originalFilename;
    }

    public String getStorageFilename() {
        return storageFilename;
    }

    public void setStorageFilename(String storageFilename) {
        this.storageFilename = storageFilename;
    }

    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    public DocumentParseStatus getParseStatus() {
        return parseStatus;
    }

    public void setParseStatus(DocumentParseStatus parseStatus) {
        this.parseStatus = parseStatus;
    }

    public String getParseMessage() {
        return parseMessage;
    }

    public void setParseMessage(String parseMessage) {
        this.parseMessage = parseMessage;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }

    public List<DocumentPage> getPages() {
        return pages;
    }

    public void setPages(List<DocumentPage> pages) {
        this.pages = pages;
    }

    public Integer getIndexStartPage() {
        return indexStartPage;
    }

    public void setIndexStartPage(Integer indexStartPage) {
        this.indexStartPage = indexStartPage;
    }

    public Integer getIndexEndPage() {
        return indexEndPage;
    }

    public void setIndexEndPage(Integer indexEndPage) {
        this.indexEndPage = indexEndPage;
    }

    public Instant getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(Instant uploadedAt) {
        this.uploadedAt = uploadedAt;
    }

    public Instant getParsedAt() {
        return parsedAt;
    }

    public void setParsedAt(Instant parsedAt) {
        this.parsedAt = parsedAt;
    }

    public DocumentIndexStatus getIndexStatus() {
        return indexStatus == null ? DocumentIndexStatus.NOT_INDEXED : indexStatus;
    }

    public void setIndexStatus(DocumentIndexStatus indexStatus) {
        this.indexStatus = indexStatus;
    }

    public String getIndexMessage() {
        return indexMessage;
    }

    public void setIndexMessage(String indexMessage) {
        this.indexMessage = indexMessage;
    }

    public String getIndexVersionKey() {
        return indexVersionKey;
    }

    public void setIndexVersionKey(String indexVersionKey) {
        this.indexVersionKey = indexVersionKey;
    }

    public int getChunkCount() {
        return chunkCount;
    }

    public void setChunkCount(int chunkCount) {
        this.chunkCount = chunkCount;
    }

    public String getEmbeddingModel() {
        return embeddingModel;
    }

    public void setEmbeddingModel(String embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    public Integer getEmbeddingDimensions() {
        return embeddingDimensions;
    }

    public void setEmbeddingDimensions(Integer embeddingDimensions) {
        this.embeddingDimensions = embeddingDimensions;
    }

    public Instant getIndexedAt() {
        return indexedAt;
    }

    public void setIndexedAt(Instant indexedAt) {
        this.indexedAt = indexedAt;
    }

    public DocumentPublishStatus getPublishStatus() {
        return publishStatus == null ? DocumentPublishStatus.DRAFT : publishStatus;
    }

    public void setPublishStatus(DocumentPublishStatus publishStatus) {
        this.publishStatus = publishStatus;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public String getPublishedBy() {
        return publishedBy;
    }

    public void setPublishedBy(String publishedBy) {
        this.publishedBy = publishedBy;
    }

    public Instant getUnpublishedAt() {
        return unpublishedAt;
    }

    public void setUnpublishedAt(Instant unpublishedAt) {
        this.unpublishedAt = unpublishedAt;
    }
}
