package com.example.multiimpl.fallback.service;

import com.example.multiimpl.fallback.config.PaymentProperties;
import com.example.multiimpl.fallback.domain.AllGatewaysUnavailableException;
import com.example.multiimpl.fallback.domain.GatewayUnavailableException;
import com.example.multiimpl.fallback.domain.PaymentRequest;
import com.example.multiimpl.fallback.domain.PaymentResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * Бизнес-логика оплаты: сервис сам решает, через какой шлюз провести платёж.
 *
 * <p>Приём: Spring внедряет в конструктор {@code List<PaymentGateway>} со всеми реализациями.
 * Порядок элементов в этом списке сервис не использует. Порядок попыток сервис строит
 * сам по настройке {@code examples.payment.gateway-priority}.
 */
@Service
public class PaymentService {

    private final List<PaymentGateway> gatewaysByPriority;

    private final PaymentProperties paymentProperties;

    /**
     * Сопоставляет реализации от контейнера с приоритетом из настроек.
     *
     * @param gateways          все bean типа {@link PaymentGateway}, которые нашёл контейнер
     * @param paymentProperties настройки с приоритетом шлюзов
     * @throws IllegalStateException если приоритет и набор реализаций не совпадают;
     *                               ошибка всплывает при старте приложения, а не на первом платеже
     */
    public PaymentService(List<PaymentGateway> gateways, PaymentProperties paymentProperties) {
        this.paymentProperties = paymentProperties;
        this.gatewaysByPriority = arrangeByPriority(gateways, paymentProperties.gatewayPriority());
    }

    /**
     * Проводит платёж через первый доступный шлюз.
     *
     * @param request заказ и сумма
     * @return результат оплаты с именем шлюза и списком пропущенных шлюзов
     * @throws AllGatewaysUnavailableException если недоступны все шлюзы
     */
    public PaymentResult pay(PaymentRequest request) {
        List<String> skippedGateways = new ArrayList<>();

        // Выбор реализации: перебираем шлюзы в порядке из настроек, пока один не проведёт платёж
        for (PaymentGateway gateway : gatewaysByPriority) {
            try {
                PaymentResult result = gateway.charge(request);

                return new PaymentResult(result.orderId(), result.amount(), result.gatewayName(),
                        result.transactionId(), List.copyOf(skippedGateways));
            } catch (GatewayUnavailableException exception) {
                // Текущий шлюз недоступен: запоминаем его и переходим к следующему
                skippedGateways.add(gateway.name());
            }
        }

        throw new AllGatewaysUnavailableException(skippedGateways);
    }

    /**
     * @return имена шлюзов в том порядке, в котором сервис будет их пробовать
     */
    public List<String> gatewayNamesByPriority() {
        return paymentProperties.gatewayPriority();
    }

    /**
     * Раскладывает реализации в порядке имён из настроек.
     *
     * @param gateways        реализации от контейнера, в любом порядке
     * @param gatewayPriority имена шлюзов из {@code examples.payment.gateway-priority}
     * @return реализации в порядке попыток
     */
    private static List<PaymentGateway> arrangeByPriority(List<PaymentGateway> gateways,
                                                          List<String> gatewayPriority) {
        Set<String> implementedNames = gateways.stream()
                .map(PaymentGateway::name)
                .collect(Collectors.toSet());
        Set<String> configuredNames = Set.copyOf(gatewayPriority);

        // Каждая реализация упомянута в настройках, и каждое имя из настроек имеет реализацию
        if (implementedNames.equals(configuredNames)) {
            // Выбор реализации: для каждого имени из настроек находим шлюз с этим именем
            return gatewayPriority.stream()
                    .map(gatewayName -> findByName(gateways, gatewayName))
                    .toList();
        }

        throw new IllegalStateException("examples.payment.gateway-priority " + gatewayPriority
                + " does not match implemented gateways " + implementedNames);
    }

    /**
     * Ищет реализацию по имени, которое возвращает {@link PaymentGateway#name()}.
     *
     * @param gateways    реализации от контейнера
     * @param gatewayName имя шлюза, например {@code "paypal"}
     * @return реализация с этим именем
     */
    private static PaymentGateway findByName(List<PaymentGateway> gateways, String gatewayName) {
        return gateways.stream()
                .filter(gateway -> gateway.name().equals(gatewayName))
                .findFirst()
                .orElseThrow();
    }
}
