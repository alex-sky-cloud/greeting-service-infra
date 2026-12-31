package com.example.lifecycle.practice;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Практические переключатели из {@code application.yml}.
 *
 * <ul>
 *     <li>ключи {@code lifecycle.practice.*} читает этот объект, а не {@code @Value} в конструкторах.</li>
 * </ul>
 */
@ConfigurationProperties("lifecycle.practice")
public class PracticeProperties {

    private String bpp = "off";

    private String constructorLoad = "off";

    private String value = "off";

    /**
     * Какой сценарий {@code BeanPostProcessor} включён.
     *
     * @return {@code off}, {@code early}, {@code provider} или {@code lazy}
     */
    public String getBpp() {
        return bpp;
    }

    /**
     * Записывает сценарий {@code BeanPostProcessor} из yaml.
     *
     * @param bpp значение {@code lifecycle.practice.bpp}
     */
    public void setBpp(String bpp) {
        this.bpp = bpp;
    }

    /**
     * Когда сервис читает счёт из базы: в конструкторе или после готовности контекста.
     *
     * @return {@code off}, {@code constructor} или {@code ready}
     */
    public String getConstructorLoad() {
        return constructorLoad;
    }

    /**
     * Записывает момент загрузки счёта из yaml.
     *
     * @param constructorLoad значение {@code lifecycle.practice.constructor-load}
     */
    public void setConstructorLoad(String constructorLoad) {
        this.constructorLoad = constructorLoad;
    }

    /**
     * Какой сценарий {@code @Value} против {@code ConfigurationProperties} включён.
     *
     * @return {@code off}, {@code field} или {@code properties}
     */
    public String getValue() {
        return value;
    }

    /**
     * Записывает сценарий шага 5 из yaml.
     *
     * @param value значение {@code lifecycle.practice.value}
     */
    public void setValue(String value) {
        this.value = value;
    }
}
