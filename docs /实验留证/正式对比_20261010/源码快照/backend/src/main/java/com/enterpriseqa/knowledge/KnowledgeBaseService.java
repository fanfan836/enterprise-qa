package com.enterpriseqa.knowledge;

import com.enterpriseqa.auth.AppUserRepository;
import com.enterpriseqa.auth.UserRole;
import com.enterpriseqa.common.ApiException;
import com.enterpriseqa.knowledge.dto.GrantUpdateRequest;
import com.enterpriseqa.knowledge.dto.KnowledgeBaseRequest;
import com.enterpriseqa.knowledge.dto.KnowledgeBaseResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class KnowledgeBaseService {

    private final KnowledgeBaseRepository knowledgeBaseRepository;
    private final KnowledgeBaseAccessService accessService;
    private final AppUserRepository appUserRepository;

    public KnowledgeBaseService(
            KnowledgeBaseRepository knowledgeBaseRepository,
            KnowledgeBaseAccessService accessService,
            AppUserRepository appUserRepository
    ) {
        this.knowledgeBaseRepository = knowledgeBaseRepository;
        this.accessService = accessService;
        this.appUserRepository = appUserRepository;
    }

    public List<KnowledgeBaseResponse> listAllForAdmin() {
        accessService.requireAdmin();
        return knowledgeBaseRepository.findAll().stream()
                .map(kb -> KnowledgeBaseResponse.from(kb, knowledgeBaseRepository.listGrantedUsernames(kb.id()).size()))
                .toList();
    }

    public List<KnowledgeBaseResponse> listAccessible() {
        if (accessService.isAdmin()) {
            return knowledgeBaseRepository.findAll().stream()
                    .map(kb -> KnowledgeBaseResponse.from(kb, knowledgeBaseRepository.listGrantedUsernames(kb.id()).size()))
                    .toList();
        }
        String username = accessService.currentUsername();
        return knowledgeBaseRepository.listGrantedKnowledgeBaseIds(username).stream()
                .map(knowledgeBaseRepository::findById)
                .flatMap(java.util.Optional::stream)
                .filter(kb -> kb.status() == KnowledgeBaseStatus.ENABLED)
                .map(kb -> KnowledgeBaseResponse.from(kb, knowledgeBaseRepository.listGrantedUsernames(kb.id()).size()))
                .toList();
    }

    public KnowledgeBaseResponse create(KnowledgeBaseRequest request) {
        accessService.requireAdmin();
        String id = UUID.randomUUID().toString();
        knowledgeBaseRepository.insert(
                id,
                request.name().strip(),
                request.description() == null ? "" : request.description().strip(),
                request.status()
        );
        return getById(id);
    }

    public KnowledgeBaseResponse update(String id, KnowledgeBaseRequest request) {
        accessService.requireAdmin();
        requireExists(id);
        knowledgeBaseRepository.update(
                id,
                request.name().strip(),
                request.description() == null ? "" : request.description().strip(),
                request.status()
        );
        return getById(id);
    }

    public KnowledgeBaseResponse getById(String id) {
        KnowledgeBaseRecord record = requireExists(id);
        if (!accessService.isAdmin() && !accessService.canAccessKnowledgeBase(id)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "无权访问该知识库");
        }
        return KnowledgeBaseResponse.from(record, knowledgeBaseRepository.listGrantedUsernames(id).size());
    }

    public List<String> listGrants(String id) {
        accessService.requireAdmin();
        requireExists(id);
        return knowledgeBaseRepository.listGrantedUsernames(id);
    }

    public List<String> updateGrants(String id, GrantUpdateRequest request) {
        accessService.requireAdmin();
        requireExists(id);
        List<String> usernames = (request.usernames() == null ? List.<String>of() : request.usernames()).stream()
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        for (String username : usernames) {
            var user = appUserRepository.findByUsername(username)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "用户不存在: " + username));
            if (user.role() != UserRole.EMPLOYEE) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "仅可为员工账号授权: " + username);
            }
        }
        knowledgeBaseRepository.replaceGrants(id, usernames);
        return listGrants(id);
    }

    public String defaultKnowledgeBaseIdForUpload() {
        accessService.requireAdmin();
        return knowledgeBaseRepository.findAll().stream()
                .filter(kb -> kb.status() == KnowledgeBaseStatus.ENABLED)
                .map(KnowledgeBaseRecord::id)
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "请先创建并启用至少一个知识库"));
    }

    private KnowledgeBaseRecord requireExists(String id) {
        return knowledgeBaseRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "知识库不存在"));
    }
}
