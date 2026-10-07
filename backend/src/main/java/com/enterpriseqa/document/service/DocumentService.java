package com.enterpriseqa.document.service;

import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.document.dto.DocumentDetailResponse;
import com.enterpriseqa.document.dto.DocumentSummaryResponse;
import com.enterpriseqa.document.dto.IndexRangeRequest;
import com.enterpriseqa.document.dto.PageTextResponse;
import com.enterpriseqa.document.model.DocumentPage;
import com.enterpriseqa.document.model.DocumentParseStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.knowledge.KnowledgeBaseAccessService;
import com.enterpriseqa.knowledge.KnowledgeBaseService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class DocumentService {

    private static final long MAX_FILE_SIZE_BYTES = 20L * 1024 * 1024;
    private static final byte[] PDF_MAGIC = "%PDF-".getBytes();

    private final DocumentRepository documentRepository;
    private final PdfParseService pdfParseService;
    private final DocumentIndexService documentIndexService;
    private final AppStorageProperties storageProperties;
    private final KnowledgeBaseAccessService knowledgeBaseAccessService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final DocumentPublishService documentPublishService;

    public DocumentService(
            DocumentRepository documentRepository,
            PdfParseService pdfParseService,
            DocumentIndexService documentIndexService,
            AppStorageProperties storageProperties,
            KnowledgeBaseAccessService knowledgeBaseAccessService,
            KnowledgeBaseService knowledgeBaseService,
            DocumentPublishService documentPublishService
    ) {
        this.documentRepository = documentRepository;
        this.pdfParseService = pdfParseService;
        this.documentIndexService = documentIndexService;
        this.storageProperties = storageProperties;
        this.knowledgeBaseAccessService = knowledgeBaseAccessService;
        this.knowledgeBaseService = knowledgeBaseService;
        this.documentPublishService = documentPublishService;
    }

    public DocumentDetailResponse upload(MultipartFile file, String knowledgeBaseId) {
        validateUpload(file);

        String originalFilename = sanitizeOriginalFilename(file.getOriginalFilename());
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "读取上传文件失败");
        }

        validatePdfMagic(content);

        String fileHash = sha256Hex(content);
        if (documentRepository.existsByFileHash(fileHash)) {
            throw new ApiException(HttpStatus.CONFLICT, "相同内容的 PDF 已上传，请勿重复导入");
        }

        String documentId = UUID.randomUUID().toString();
        String storageFilename = documentId + ".pdf";
        Path storedFile = storageProperties.filesDirectory().resolve(storageFilename);

        try {
            Files.copy(file.getInputStream(), storedFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "保存 PDF 原文件失败");
        }

        PdfParseService.ParseOutcome outcome = pdfParseService.parse(storedFile);

        String kbId = (knowledgeBaseId == null || knowledgeBaseId.isBlank())
                ? knowledgeBaseService.defaultKnowledgeBaseIdForUpload()
                : knowledgeBaseId.strip();
        knowledgeBaseService.getById(kbId);

        DocumentRecord record = new DocumentRecord();
        record.setId(documentId);
        record.setKnowledgeBaseId(kbId);
        record.setOriginalFilename(originalFilename);
        record.setStorageFilename(storageFilename);
        record.setFileHash(fileHash);
        record.setFileSizeBytes(content.length);
        record.setParseStatus(outcome.status());
        record.setParseMessage(outcome.message());
        record.setTotalPages(outcome.totalPages());
        record.setPages(outcome.pages());
        record.setUploadedAt(Instant.now());
        record.setParsedAt(Instant.now());
        record.setPublishStatus(DocumentPublishStatus.DRAFT);

        if (outcome.status() == DocumentParseStatus.PARSED && outcome.totalPages() > 0) {
            record.setIndexStartPage(1);
            record.setIndexEndPage(outcome.totalPages());
        }

        documentRepository.save(record);
        return DocumentDetailResponse.from(record);
    }

    public List<DocumentSummaryResponse> listDocuments() {
        return knowledgeBaseAccessService.filterAccessibleDocuments(documentRepository.findAll()).stream()
                .map(DocumentSummaryResponse::from)
                .toList();
    }

    public DocumentDetailResponse getDocument(String id) {
        return DocumentDetailResponse.from(knowledgeBaseAccessService.requireAccessibleDocument(id));
    }

    public PageTextResponse getPageText(String id, int pageNumber) {
        DocumentRecord record = knowledgeBaseAccessService.requireAccessibleDocument(id);

        if (pageNumber < 1 || pageNumber > record.getTotalPages()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "页码超出范围（1-" + record.getTotalPages() + "）");
        }

        DocumentPage page = record.getPages().stream()
                .filter(item -> item.pageNumber() == pageNumber)
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "未找到指定页内容"));

        return PageTextResponse.from(record.getId(), page);
    }

    public DocumentDetailResponse updateIndexRange(String id, IndexRangeRequest request) {
        DocumentRecord record = documentRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));

        if (record.getParseStatus() != DocumentParseStatus.PARSED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅解析成功的文档可设置入库页码范围");
        }

        int start = request.startPage();
        int end = request.endPage();
        if (start < 1 || end < start || end > record.getTotalPages()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "页码范围无效，请在 1-" + record.getTotalPages() + " 内选择，且起始页不大于结束页"
            );
        }

        documentIndexService.resetIndexStateIfRangeChanged(record, start, end);
        documentPublishService.markDraftAfterContentChange(record);
        record.setIndexStartPage(start);
        record.setIndexEndPage(end);
        documentRepository.save(record);
        return DocumentDetailResponse.from(record);
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "请选择 PDF 文件");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "文件大小不能超过 20MB");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "仅支持 .pdf 文件");
        }
        String contentType = file.getContentType();
        if (contentType != null
                && !contentType.equalsIgnoreCase("application/pdf")
                && !contentType.equalsIgnoreCase("application/x-pdf")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "文件类型不是 PDF");
        }
    }

    private void validatePdfMagic(byte[] content) {
        if (content.length < PDF_MAGIC.length) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "文件不是有效的 PDF 格式");
        }
        for (int i = 0; i < PDF_MAGIC.length; i++) {
            if (content[i] != PDF_MAGIC[i]) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "文件不是有效的 PDF 格式（缺少 PDF 文件头）");
            }
        }
    }

    private String sanitizeOriginalFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "unknown.pdf";
        }
        String normalized = filename.replace("\\", "/");
        int lastSlash = normalized.lastIndexOf('/');
        return lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
    }

    private String sha256Hex(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream input = new java.io.ByteArrayInputStream(content);
                 DigestInputStream digestStream = new DigestInputStream(input, digest)) {
                digestStream.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "计算文件哈希失败");
        }
    }
}
