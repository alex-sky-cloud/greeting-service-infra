package com.example.lifecycle.config;

import com.example.lifecycle.jfr.BeanSteps;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;

import jakarta.annotation.PostConstruct;

/**
 * Показывает, как автоконфигурация подставляет {@code DataSource}.
 *
 * <ul>
 *     <li>класс сам {@code DataSource} не создаёт;</li>
 *     <li>конструктор получает бин {@code dataSource} типа {@code HikariDataSource}
 *     из {@code DataSourceAutoConfiguration};</li>
 *     <li>метод с {@code @PostConstruct} открывает соединение и читает продукт СУБД — к этому моменту Flyway уже накатил схему.</li>
 * </ul>
 */
@Configuration
public class DataSourceProbeConfig {

    private final DataSource dataSource;

    /**
     * Принимает {@code DataSource}, который собрал Spring Boot.
     *
     * @param dataSource пул Hikari к PostgreSQL
     */
    public DataSourceProbeConfig(DataSource dataSource) {
        this.dataSource = dataSource;
        BeanSteps.commit("dataSourceProbeConfig", getClass(), "constructor",
                "DataSource=" + dataSource.getClass().getName());
    }

    /**
     * Проверяет, что пул уже говорит с PostgreSQL.
     *
     * @throws Exception если соединение не открылось
     */
    @PostConstruct
    void verifyPostgres() throws Exception {

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            BeanSteps.commit("dataSourceProbeConfig", getClass(), "postConstruct",
                    meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion());
        }
    }
}
