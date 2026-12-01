package com.example.multiimpl.conditional.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки {@code examples.storage} из {@code application.yml}.
 *
 * @param type      тип хранилища: {@code memory} или {@code filesystem}
 * @param directory папка для файлового хранилища
 */
@ConfigurationProperties(prefix = "examples.storage")
public record StorageProperties(String type, Path directory) {
}
