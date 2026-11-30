package com.example.reactorworkshop.config;

import io.r2dbc.proxy.ProxyConnectionFactory;
import io.r2dbc.proxy.support.QueryExecutionInfoFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.r2dbc.autoconfigure.ProxyConnectionFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Локальный pretty-лог SQL для Spring Data R2DBC через {@code r2dbc-proxy}.
 * Hibernate {@code format_sql} здесь не работает: стек без JPA/Hibernate.
 * p6spy тоже JDBC-only.
 *
 * <p>Spring Boot 3.4+ / 4 при наличии {@code io.r2dbc:r2dbc-proxy} на classpath
 * оборачивает уже собранный (в т.ч. pooled) {@code ConnectionFactory} в
 * {@code R2dbcProxyAutoConfiguration}. Свой {@code @Bean ConnectionFactory}
 * не регистрируем — иначе теряется пул.
 *
 * <ul>
 *   <li>Профиль {@code local} — на VPS лог запросов не включаем.</li>
 *   <li>Имя бина уникально, чтобы не пересечься с T01/T02.</li>
 *   <li>Параметры биндингов пишет formatter, отдельный logger PARAM не нужен.</li>
 * </ul>
 *
 * <p>Форма лога:
 * <pre>{@code
 * Query: SELECT ... FROM reactor_workshop.readings WHERE meter_id = $1
 * Bindings: [$1=42]
 * Time: 3
 * }</pre>
 */
@Configuration
@Profile("local")
public class LocalR2dbcSqlLogConfig {

    /**
     * Logger именно этого класса: уровень задаётся в {@code application-local.yml}.
     */
    private static final Logger log = LoggerFactory.getLogger(LocalR2dbcSqlLogConfig.class);

    /**
     * Регистрирует customizer для {@link ProxyConnectionFactory.Builder}.
     * Boot применяет его внутри {@code ConnectionFactoryDecorator}, поверх пула.
     *
     * @return customizer с {@code onAfterQuery} и formatter query/bindings/time
     */
    @Bean
    public ProxyConnectionFactoryCustomizer localPrettySqlProxyConnectionFactoryCustomizer() {
        QueryExecutionInfoFormatter formatter = createPrettySqlFormatter();

        return builder -> builder.onAfterQuery(queryInfo -> {

            if (log.isInfoEnabled()) {

                log.info("{}", formatter.format(queryInfo));
            }
        });
    }

    /**
     * Собирает formatter:
     * <ul>
     *   <li>{@code showQuery} — текст SQL.</li>
     *   <li>{@code showBindings} — связанные параметры.</li>
     *   <li>{@code showTime} — длительность выполнения.</li>
     *   <li>{@code newLine} — переносы между секциями, чтобы читать как pretty print.</li>
     * </ul>
     *
     * @return настроенный {@link QueryExecutionInfoFormatter}
     */
    private QueryExecutionInfoFormatter createPrettySqlFormatter() {
        return new QueryExecutionInfoFormatter()
                .showTime()
                .newLine()
                .showQuery()
                .newLine()
                .showBindings()
                .newLine();
    }
}
