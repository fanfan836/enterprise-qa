package com.enterpriseqa.knowledge;

import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HistoricalContentAccessTest {

    @Mock
    private KnowledgeBaseRepository knowledgeBaseRepository;

    @Mock
    private DocumentRepository documentRepository;

    private KnowledgeBaseAccessService accessService;

    @BeforeEach
    void setUp() {
        accessService = new KnowledgeBaseAccessService(knowledgeBaseRepository, documentRepository);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "employee",
                        "n/a",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );
    }

    @Test
    void shouldDenyWhenKnowledgeBaseDisabled() {
        DocumentRecord doc = publishedDoc("kb-1");
        when(knowledgeBaseRepository.findById("kb-1"))
                .thenReturn(Optional.of(new KnowledgeBaseRecord(
                        "kb-1", "默认", "", KnowledgeBaseStatus.DISABLED, null, null
                )));

        HistoricalContentAccess access = accessService.evaluateHistoricalContentAccess(doc);

        assertThat(access.permitted()).isFalse();
        assertThat(access.reason()).contains("停用");
    }

    @Test
    void shouldDenyWhenDocumentUnpublished() {
        DocumentRecord doc = publishedDoc("kb-1");
        doc.setPublishStatus(DocumentPublishStatus.UNPUBLISHED);
        when(knowledgeBaseRepository.findById("kb-1"))
                .thenReturn(Optional.of(enabledKb("kb-1")));
        when(knowledgeBaseRepository.hasGrant("kb-1", "employee")).thenReturn(true);

        HistoricalContentAccess access = accessService.evaluateHistoricalContentAccess(doc);

        assertThat(access.permitted()).isFalse();
        assertThat(access.reason()).contains("下架");
    }

    @Test
    void shouldAllowWhenGrantedAndPublished() {
        DocumentRecord doc = publishedDoc("kb-1");
        when(knowledgeBaseRepository.findById("kb-1"))
                .thenReturn(Optional.of(enabledKb("kb-1")));
        when(knowledgeBaseRepository.hasGrant("kb-1", "employee")).thenReturn(true);

        HistoricalContentAccess access = accessService.evaluateHistoricalContentAccess(doc);

        assertThat(access.permitted()).isTrue();
    }

    private static DocumentRecord publishedDoc(String kbId) {
        DocumentRecord doc = new DocumentRecord();
        doc.setId("doc-1");
        doc.setKnowledgeBaseId(kbId);
        doc.setPublishStatus(DocumentPublishStatus.PUBLISHED);
        return doc;
    }

    private static KnowledgeBaseRecord enabledKb(String id) {
        return new KnowledgeBaseRecord(id, "默认", "", KnowledgeBaseStatus.ENABLED, null, null);
    }
}
