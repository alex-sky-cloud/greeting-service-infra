package com.example.lifecycle.demo;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Настройки демонстрации HTTP-клиентов из {@code application.yml}.
 *
 * <p>Число клиентов и повтор запроса к Tomcat читаются из {@code lifecycle.demo},
 * а не хранятся статическими полями в {@link ConcurrentAccountRequests}.</p>
 */
@ConfigurationProperties("lifecycle.demo")
public class DemoProperties {

    private int users;

    private int httpMaxAttempts = 10;

    private Duration httpRetryPause = Duration.ofMillis(100);

    /**
     * Сколько клиентов {@code user-N} запускать после старта.
     *
     * @return значение {@code lifecycle.demo.users}
     */
    public int getUsers() {
        return users;
    }

    /**
     * Записывает число клиентов из yaml.
     *
     * @param users число клиентов
     */
    public void setUsers(int users) {
        this.users = users;
    }

    /**
     * Сколько раз повторять HTTP-запрос, пока Tomcat не примет соединение.
     *
     * @return значение {@code lifecycle.demo.http-max-attempts}
     */
    public int getHttpMaxAttempts() {
        return httpMaxAttempts;
    }

    /**
     * Записывает число попыток из yaml.
     *
     * @param httpMaxAttempts число попыток
     */
    public void setHttpMaxAttempts(int httpMaxAttempts) {
        this.httpMaxAttempts = httpMaxAttempts;
    }

    /**
     * Пауза между повторными HTTP-запросами.
     *
     * @return значение {@code lifecycle.demo.http-retry-pause}
     */
    public Duration getHttpRetryPause() {
        return httpRetryPause;
    }

    /**
     * Записывает паузу из yaml.
     *
     * @param httpRetryPause пауза между попытками
     */
    public void setHttpRetryPause(Duration httpRetryPause) {
        this.httpRetryPause = httpRetryPause;
    }
}
