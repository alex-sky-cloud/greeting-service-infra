package com.example.multiimpl;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Точка входа. {@link SpringBootApplication} включает сканирование пакета
 * {@code com.example.multiimpl} и всех его подпакетов, поэтому Spring находит
 * реализации во всех четырёх примерах: {@code ordered}, {@code supports},
 * {@code generics}, {@code conditional}.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class MultiImplementationExamplesApplication {

    /**
     * Запускает приложение и создаёт {@code ApplicationContext}.
     *
     * @param args аргументы командной строки, например {@code --examples.storage.type=filesystem}
     */
    public static void main(String[] args) {
        SpringApplication.run(MultiImplementationExamplesApplication.class, args);
    }
}
