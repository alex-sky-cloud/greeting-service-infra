package com.example.multiimpl.fallback.domain;

/**
 * Шлюз сейчас не принимает платежи.
 */
public class GatewayUnavailableException extends RuntimeException {

    /**
     * @param gatewayName имя шлюза, например {@code "stripe"}
     */
    public GatewayUnavailableException(String gatewayName) {
        super("Payment gateway is unavailable: " + gatewayName);
    }
}
