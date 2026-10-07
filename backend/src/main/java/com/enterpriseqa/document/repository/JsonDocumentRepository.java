package com.enterpriseqa.document.repository;

import com.enterpriseqa.config.AppStorageProperties;
import com.enterpriseqa.document.model.DocumentRecord;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Repository
public class JsonDocumentRepository implements DocumentRepository {

    private final AppStorageProperties storageProperties;
    private final ObjectMapper objectMapper;

    public JsonDocumentRepository(AppStorageProperties storageProperties) {
        this.storageProperties = storageProperties;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(storageProperties.metadataDirectory());
        Files.createDirectories(storageProperties.filesDirectory());
    }

    @Override
    public DocumentRecord save(DocumentRecord record) {
        try {
            Path target = metadataPath(record.getId());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(target.toFile(), record);
            return record;
        } catch (IOException ex) {
            throw new IllegalStateException("保存文档元数据失败: " + record.getId(), ex);
        }
    }

    @Override
    public Optional<DocumentRecord> findById(String id) {
        Path target = metadataPath(id);
        if (!Files.exists(target)) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(target.toFile(), DocumentRecord.class));
        } catch (IOException ex) {
            throw new IllegalStateException("读取文档元数据失败: " + id, ex);
        }
    }

    @Override
    public List<DocumentRecord> findAll() {
        Path metadataDir = storageProperties.metadataDirectory();
        if (!Files.exists(metadataDir)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.list(metadataDir)) {
            List<DocumentRecord> records = new ArrayList<>();
            paths.filter(path -> path.toString().endsWith(".json"))
                    .forEach(path -> findById(path.getFileName().toString().replace(".json", ""))
                            .ifPresent(records::add));
            records.sort(Comparator.comparing(DocumentRecord::getUploadedAt).reversed());
            return records;
        } catch (IOException ex) {
            throw new IllegalStateException("列出文档元数据失败", ex);
        }
    }

    @Override
    public boolean existsByFileHash(String fileHash) {
        return findAll().stream().anyMatch(record -> fileHash.equals(record.getFileHash()));
    }

    private Path metadataPath(String id) {
        return storageProperties.metadataDirectory().resolve(id + ".json");
    }
}
