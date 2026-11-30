package com.example.multiimpl.supports.controller;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import com.example.multiimpl.supports.service.ShippingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP-вход примера {@code supports}. Контроллер не знает, какие калькуляторы доставки
 * существуют и как между ними выбирают.
 */
@RestController
@RequestMapping("/api/shipping")
public class ShippingController {

    private final ShippingService shippingService;

    /**
     * @param shippingService сервис доставки
     */
    public ShippingController(ShippingService shippingService) {
        this.shippingService = shippingService;
    }

    /**
     * Считает стоимость доставки.
     *
     * @param parcel тело запроса, например {@code {"weightKg":2,"destinationCountry":"DE"}}
     * @return цена и имя калькулятора
     */
    @PostMapping("/quotes")
    public ShippingQuote quote(@Valid @RequestBody Parcel parcel) {
        return shippingService.quote(parcel);
    }
}
