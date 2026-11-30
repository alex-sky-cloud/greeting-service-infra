package com.example.multiimpl.supports.domain;

/**
 * Ни один калькулятор не взялся считать доставку для посылки.
 */
public class NoShippingCalculatorException extends RuntimeException {

    /**
     * @param parcel посылка, для которой не нашлось калькулятора
     */
    public NoShippingCalculatorException(Parcel parcel) {
        super("No shipping calculator supports parcel " + parcel);
    }
}
