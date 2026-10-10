package com.enterpriseqa.document.repository;

import com.enterpriseqa.document.model.DocumentRecord;

import java.util.List;
import java.util.Optional;

/**
 * 文档元数据存储接口。当前由 JSON 文件实现，后续可替换为 PostgreSQL 实现。
 */
public interface DocumentRepository {

    DocumentRecord save(DocumentRecord record);

    Optional<DocumentRecord> findById(String id);

    List<DocumentRecord> findAll();

    boolean existsByFileHash(String fileHash);
}
