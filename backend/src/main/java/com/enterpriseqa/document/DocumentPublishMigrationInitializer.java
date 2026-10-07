package com.enterpriseqa.document;

import com.enterpriseqa.config.SchemaMigrationRepository;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(30)
public class DocumentPublishMigrationInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DocumentPublishMigrationInitializer.class);
    private static final String MIGRATION_ID = "v03_publish_default_draft_v1";

    private final SchemaMigrationRepository schemaMigrationRepository;
    private final DocumentRepository documentRepository;

    public DocumentPublishMigrationInitializer(
            SchemaMigrationRepository schemaMigrationRepository,
            DocumentRepository documentRepository
    ) {
        this.schemaMigrationRepository = schemaMigrationRepository;
        this.documentRepository = documentRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        schemaMigrationRepository.ensureTable();
        if (schemaMigrationRepository.isApplied(MIGRATION_ID)) {
            return;
        }

        int defaulted = 0;
        int resetAutoPublished = 0;
        for (DocumentRecord record : documentRepository.findAll()) {
            boolean changed = false;
            if (record.getPublishStatus() == null) {
                record.setPublishStatus(DocumentPublishStatus.DRAFT);
                record.setPublishedAt(null);
                record.setPublishedBy(null);
                record.setUnpublishedAt(null);
                defaulted++;
                changed = true;
            } else if (record.getPublishStatus() == DocumentPublishStatus.PUBLISHED
                    && (record.getPublishedBy() == null || record.getPublishedBy().isBlank())) {
                // 撤销旧版“索引即发布”的自动标记，管理员须重新确认发布
                record.setPublishStatus(DocumentPublishStatus.DRAFT);
                record.setPublishedAt(null);
                record.setPublishedBy(null);
                record.setUnpublishedAt(null);
                resetAutoPublished++;
                changed = true;
            }
            if (changed) {
                documentRepository.save(record);
            }
        }

        schemaMigrationRepository.markApplied(MIGRATION_ID);
        log.info(
                "Applied publish migration {}: {} defaulted to draft, {} auto-published reset to draft",
                MIGRATION_ID,
                defaulted,
                resetAutoPublished
        );
    }
}
