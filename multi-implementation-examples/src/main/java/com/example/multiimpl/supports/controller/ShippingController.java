package com.example.multiimpl.supports.controller;

import com.example.multiimpl.supports.domain.Parcel;
import com.example.multiimpl.supports.domain.ShippingQuote;
import com.example.multiimpl.supports.service.ShippingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Принимает посылку и передаёт её в сервис.
 */
@RestController
public class ShippingController {

    private final ShippingService shippingService;

    /**
     * @param shippingService сервис доставки
     */
    public ShippingController(ShippingService shippingService) {
        this.shippingService = shippingService;
    }

    /**
     * @param parcel тело запроса, например {@code {"weightKg":2,"destinationCountry":"RU"}}
     * @return цена доставки
     */
    @PostMapping("/api/shipping/quotes")
    public ShippingQuote quote(@Valid @RequestBody Parcel parcel) {
        return shippingService.quote(parcel);
    }
}
