package com.example.lifecycle.practice.properties;

import com.example.lifecycle.practice.account.AccountConstructorLoadProbe;
import com.example.lifecycle.practice.account.AccountReadyLoad;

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
     * Какой учебный сценарий загрузки счёта включён.
     * Сервис {@code AccountServiceImpl} этот ключ не читает.
     *
     * @return {@code off}, {@code constructor} ({@link AccountConstructorLoadProbe})
     * или {@code ready} ({@link AccountReadyLoad})
     */
    public String getConstructorLoad() {
        return constructorLoad;
    }

    /**
     * Записывает учебный сценарий загрузки счёта из yaml.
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
