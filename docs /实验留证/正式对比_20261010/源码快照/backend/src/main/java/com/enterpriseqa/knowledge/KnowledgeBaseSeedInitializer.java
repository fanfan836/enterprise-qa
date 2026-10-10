package com.enterpriseqa.knowledge;

import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Order(25)
public class KnowledgeBaseSeedInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseSeedInitializer.class);
    private static final String DEFAULT_KB_ID = "default-kb";

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final DocumentRepository documentRepository;

    public KnowledgeBaseSeedInitializer(
            KnowledgeBaseRepository knowledgeBaseRepository,
            DocumentRepository documentRepository
    ) {
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.documentRepository = documentRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        knowledgeBaseRepository.ensureSchema();

        if (knowledgeBaseRepository.count() == 0) {
            knowledgeBaseRepository.insert(
                    DEFAULT_KB_ID,
                    "制度知识库",
                    "默认知识库，用于存放已导入的制度 PDF",
                    KnowledgeBaseStatus.ENABLED
            );
            knowledgeBaseRepository.replaceGrants(DEFAULT_KB_ID, List.of("employee"));
            log.info("Seeded default knowledge base: {}", DEFAULT_KB_ID);
        }

        String defaultId = knowledgeBaseRepository.findAll().stream()
                .filter(kb -> kb.status() == KnowledgeBaseStatus.ENABLED)
                .map(KnowledgeBaseRecord::id)
                .findFirst()
                .orElse(DEFAULT_KB_ID);

        int migrated = 0;
        for (DocumentRecord record : documentRepository.findAll()) {
            if (record.getKnowledgeBaseId() == null || record.getKnowledgeBaseId().isBlank()) {
                record.setKnowledgeBaseId(defaultId);
                documentRepository.save(record);
                migrated++;
            }
        }
        if (migrated > 0) {
            log.info("Assigned {} documents to knowledge base {}", migrated, defaultId);
        }
    }
}
