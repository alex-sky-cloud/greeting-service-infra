package com.example.multiimpl.conditional.config;

import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Настройки хранилища из {@code application.yml}, префикс {@code examples.storage}.
 *
 * @param type      {@code memory} или {@code filesystem}. По этому значению Spring при старте
 *                  решает, какую реализацию {@code DocumentStorage} зарегистрировать.
 * @param directory каталог для реализации {@code filesystem}
 */
@ConfigurationProperties(prefix = "examples.storage")
public record StorageProperties(String type, Path directory) {
}
