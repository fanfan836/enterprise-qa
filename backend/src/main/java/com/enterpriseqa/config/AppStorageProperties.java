package com.enterpriseqa.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

@ConfigurationProperties(prefix = "app.storage")
public class AppStorageProperties {

    private String baseDir = "./data";
    private String filesSubdir = "files";
    private String metadataSubdir = "metadata";

    public String getBaseDir() {
        return baseDir;
    }

    public void setBaseDir(String baseDir) {
        this.baseDir = baseDir;
    }

    public String getFilesSubdir() {
        return filesSubdir;
    }

    public void setFilesSubdir(String filesSubdir) {
        this.filesSubdir = filesSubdir;
    }

    public String getMetadataSubdir() {
        return metadataSubdir;
    }

    public void setMetadataSubdir(String metadataSubdir) {
        this.metadataSubdir = metadataSubdir;
    }

    public Path filesDirectory() {
        return Path.of(baseDir, filesSubdir);
    }

    public Path metadataDirectory() {
        return Path.of(baseDir, metadataSubdir);
    }
}
