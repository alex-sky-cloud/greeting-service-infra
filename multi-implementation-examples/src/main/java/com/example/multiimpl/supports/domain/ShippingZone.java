package com.example.multiimpl.supports.domain;

/**
 * Зона доставки относительно страны магазина.
 */
public enum ShippingZone {

    /**
     * Страна назначения совпадает со страной магазина.
     */
    DOMESTIC,

    /**
     * Страна назначения отличается от страны магазина.
     */
    INTERNATIONAL
}
