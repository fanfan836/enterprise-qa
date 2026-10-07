package com.enterpriseqa.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({
        AppStorageProperties.class,
        AppIndexProperties.class,
        OllamaProperties.class,
        AppRagProperties.class,
        AppAuthProperties.class
})
public class AppConfig {
}
