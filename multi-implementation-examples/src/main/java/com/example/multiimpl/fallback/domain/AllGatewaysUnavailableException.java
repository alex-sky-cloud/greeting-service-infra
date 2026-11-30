package com.example.multiimpl.fallback.domain;

import java.util.List;

/**
 * Ни один шлюз из списка не смог провести платёж.
 */
public class AllGatewaysUnavailableException extends RuntimeException {

    /**
     * @param triedGateways имена шлюзов в том порядке, в котором сервис их пробовал
     */
    public AllGatewaysUnavailableException(List<String> triedGateways) {
        super("All payment gateways are unavailable: " + triedGateways);
    }
}
