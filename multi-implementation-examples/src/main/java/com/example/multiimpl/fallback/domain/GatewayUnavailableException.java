package com.example.multiimpl.fallback.domain;

/**
 * Шлюз не может принять платёж прямо сейчас: например, у него сбой сети или плановые работы.
 * Это сигнал сервису перейти к следующему шлюзу.
 */
public class GatewayUnavailableException extends RuntimeException {

    /**
     * @param gatewayName имя недоступного шлюза
     */
    public GatewayUnavailableException(String gatewayName) {
        super("Payment gateway is unavailable: " + gatewayName);
    }
}
