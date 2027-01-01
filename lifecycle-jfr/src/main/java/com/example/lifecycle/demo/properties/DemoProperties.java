package com.example.lifecycle.demo.properties;

import com.example.lifecycle.jfr.bean.BeanStepEvent;

import com.example.lifecycle.demo.ConcurrentAccountRequests;
import com.example.lifecycle.jfr.bean.BeanSteps;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Настройки демонстрации HTTP-клиентов из {@code application.yml}.
 *
 * <ul>
 *     <li>число клиентов и повтор запроса к Tomcat читаются из блока {@code lifecycle.demo};</li>
 *     <li>их не хранят статическими полями в пользовательском классе {@link ConcurrentAccountRequests};</li>
 *     <li>значения из {@code Environment} записывает
 *     {@code ConfigurationPropertiesBindingPostProcessor.postProcessBeforeInitialization()} на шаге 7;</li>
 *     <li>явный конструктор нужен только журналу жизненного цикла: без него шаг 4 этого объекта в журнал не попадёт.</li>
 * </ul>
 */
@ConfigurationProperties("lifecycle.demo")
public class DemoProperties {

    public static final String BEAN_LOG_NAME = "demoProperties";

    private int users;

    private int httpMaxAttempts = 10;

    /**
     * Пауза между повторными HTTP-запросами.
     *
     * <ul>
     *     <li>тип {@code Duration}: это длина промежутка, например {@code 100ms}, а не момент на часах;</li>
     *     <li>{@code OffsetDateTime} здесь не подходит: yaml задаёт паузу {@code lifecycle.demo.http-retry-pause},
     *     а не дату и смещение.</li>
     * </ul>
     */
    private Duration httpRetryPause = Duration.ofMillis(100);

    /**
     * Явный конструктор нужен только для журнала жизненного цикла.
     * <ul>
     *     <li>у класса с {@code @ConfigurationProperties} свой конструктор обычно не пишут:
     *     IoC-контейнер создаёт объект конструктором по умолчанию;</li>
     *     <li>затем обработчик {@code ConfigurationPropertiesBindingPostProcessor} на шаге 7,
     *     в методе {@code postProcessBeforeInitialization()}, копирует значения из yaml в поля через setter-методы;</li>
     *     <li>здесь конструктор написан явно, чтобы в момент создания объекта (шаг 4)
     *     вызвать {@link BeanSteps#commit(String, Class, String, String)} и показать, что yaml ещё не скопирован.
     *     В полях в этот момент значения по умолчанию из класса.</li>
     * </ul>
     */
    public DemoProperties() {
        // Пользовательский класс BeanSteps методом commit() создаёт объект BeanStepEvent и печатает строку [lifecycle].
        // Без этого вызова шаг 4 не попадёт в журнал и в файл .jfr.
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "constructor",
                "users=" + users
                        + " httpMaxAttempts=" + httpMaxAttempts
                        + " httpRetryPause=" + httpRetryPause);
    }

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
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setUsers",
                "users=" + users);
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
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setHttpMaxAttempts",
                "httpMaxAttempts=" + httpMaxAttempts);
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
        BeanSteps.commit(BEAN_LOG_NAME, getClass(), "setHttpRetryPause",
                "httpRetryPause=" + httpRetryPause);
    }
}
