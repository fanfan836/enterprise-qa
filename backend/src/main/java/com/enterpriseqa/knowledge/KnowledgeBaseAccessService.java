package com.enterpriseqa.knowledge;

import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.document.model.DocumentPublishStatus;
import com.enterpriseqa.document.model.DocumentRecord;
import com.enterpriseqa.document.repository.DocumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class KnowledgeBaseAccessService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final DocumentRepository documentRepository;

    public KnowledgeBaseAccessService(
            KnowledgeBaseRepository knowledgeBaseRepository,
            DocumentRepository documentRepository
    ) {
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.documentRepository = documentRepository;
    }

    public boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }

    public String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "未登录");
        }
        return auth.getName();
    }

    public boolean canAccessKnowledgeBase(String knowledgeBaseId) {
        if (isAdmin()) {
            return knowledgeBaseRepository.findById(knowledgeBaseId).isPresent();
        }
        String username = currentUsername();
        return knowledgeBaseRepository.findById(knowledgeBaseId)
                .filter(kb -> kb.status() == KnowledgeBaseStatus.ENABLED)
                .filter(kb -> knowledgeBaseRepository.hasGrant(knowledgeBaseId, username))
                .isPresent();
    }

    public boolean canAccessDocument(DocumentRecord record) {
        if (record == null || record.getKnowledgeBaseId() == null || record.getKnowledgeBaseId().isBlank()) {
            return isAdmin();
        }
        if (isAdmin()) {
            return true;
        }
        if (record.getPublishStatus() != DocumentPublishStatus.PUBLISHED) {
            return false;
        }
        return canAccessKnowledgeBase(record.getKnowledgeBaseId());
    }

    public DocumentRecord requireAccessibleDocument(String documentId) {
        DocumentRecord record = documentRepository.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "文档不存在"));
        if (!canAccessDocument(record)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "无权访问该资料");
        }
        return record;
    }

    public List<DocumentRecord> filterAccessibleDocuments(List<DocumentRecord> records) {
        if (isAdmin()) {
            return records;
        }
        return records.stream().filter(this::canAccessDocument).toList();
    }

    public Set<String> accessibleDocumentIds() {
        if (isAdmin()) {
            return documentRepository.findAll().stream()
                    .map(DocumentRecord::getId)
                    .collect(java.util.stream.Collectors.toSet());
        }
        Set<String> grantedKbIds = new HashSet<>(knowledgeBaseRepository.listGrantedKnowledgeBaseIds(currentUsername()));
        return documentRepository.findAll().stream()
                .filter(doc -> doc.getKnowledgeBaseId() != null && grantedKbIds.contains(doc.getKnowledgeBaseId()))
                .filter(doc -> knowledgeBaseRepository.findById(doc.getKnowledgeBaseId())
                        .map(kb -> kb.status() == KnowledgeBaseStatus.ENABLED)
                        .orElse(false))
                .filter(doc -> doc.getPublishStatus() == DocumentPublishStatus.PUBLISHED)
                .map(DocumentRecord::getId)
                .collect(java.util.stream.Collectors.toSet());
    }

    public void requireAdmin() {
        if (!isAdmin()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "仅管理员可执行此操作");
        }
    }

    public KnowledgeBaseRecord requireQueryableKnowledgeBase(String id) {
        KnowledgeBaseRecord record = knowledgeBaseRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "知识库不存在"));
        if (!canAccessKnowledgeBase(id)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "无权访问该知识库");
        }
        if (record.status() != KnowledgeBaseStatus.ENABLED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "知识库已停用");
        }
        return record;
    }

    public HistoricalContentAccess evaluateHistoricalKnowledgeBaseAccess(String id) {
        var record = knowledgeBaseRepository.findById(id);
        if (record.isEmpty()) return HistoricalContentAccess.deny("关联知识库不存在");
        if (record.get().status() != KnowledgeBaseStatus.ENABLED)
            return HistoricalContentAccess.deny("知识库已停用");
        if (!isAdmin() && !knowledgeBaseRepository.hasGrant(id, currentUsername()))
            return HistoricalContentAccess.deny("当前无权查看该知识库");
        return HistoricalContentAccess.permit();
    }

    public String knowledgeBaseDisplayName(String id) {
        return knowledgeBaseRepository.findById(id).map(KnowledgeBaseRecord::name).orElse("—");
    }

    /**
     * 历史问答内容展示时的权限复核：知识库存在/启用、授权、文档已发布。
     */
    public HistoricalContentAccess evaluateHistoricalContentAccess(DocumentRecord record) {
        if (record == null) {
            return HistoricalContentAccess.deny("关联资料已不存在");
        }
        String knowledgeBaseId = record.getKnowledgeBaseId();
        if (knowledgeBaseId == null || knowledgeBaseId.isBlank()) {
            if (!isAdmin()) {
                return HistoricalContentAccess.deny("当前无权查看该资料");
            }
        } else {
            var kb = knowledgeBaseRepository.findById(knowledgeBaseId);
            if (kb.isEmpty()) {
                return HistoricalContentAccess.deny("关联知识库不存在");
            }
            if (kb.get().status() != KnowledgeBaseStatus.ENABLED) {
                return HistoricalContentAccess.deny("知识库已停用");
            }
            if (!isAdmin() && !knowledgeBaseRepository.hasGrant(knowledgeBaseId, currentUsername())) {
                return HistoricalContentAccess.deny("当前无权查看该资料");
            }
        }
        if (record.getPublishStatus() != DocumentPublishStatus.PUBLISHED) {
            return HistoricalContentAccess.deny("资料已下架或未发布，历史内容暂不可展示");
        }
        return HistoricalContentAccess.permit();
    }
}
