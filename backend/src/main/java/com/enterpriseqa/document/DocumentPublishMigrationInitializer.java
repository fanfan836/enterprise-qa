package com.enterpriseqa.document;

import com.enterpriseqa.document.model.DocumentIndexStatus;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.ChunkRepository;
import com.enterpriseqa.document.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@Order(30)
public class DocumentPublishMigrationInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DocumentPublishMigrationInitializer.class);

    private final DocumentRepository documentRepository;
    private final ChunkRepository chunkRepository;

    public DocumentPublishMigrationInitializer(
            DocumentRepository documentRepository,
            ChunkRepository chunkRepository
    ) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        int migrated = 0;
        for (DocumentRecord record : documentRepository.findAll()) {
            if (record.getPublishStatus() != null) {
                continue;
            }
            if (record.getIndexStatus() == DocumentIndexStatus.INDEXED
                    && chunkRepository.countActiveByDocumentId(record.getId()) > 0) {
                record.setPublishStatus(DocumentPublishStatus.PUBLISHED);
                record.setPublishedAt(record.getIndexedAt() != null ? record.getIndexedAt() : Instant.now());
            } else {
                record.setPublishStatus(DocumentPublishStatus.DRAFT);
            }
            documentRepository.save(record);
            migrated++;
        }
        if (migrated > 0) {
            log.info("Initialized publish status for {} documents", migrated);
        }
    }
}
