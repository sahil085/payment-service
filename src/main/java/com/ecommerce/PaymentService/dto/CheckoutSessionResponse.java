package com.ecommerce.PaymentService.dto;

import com.ecommerce.PaymentService.enums.PaymentStatus;
import lombok.Builder;

@Builder
public record CheckoutSessionResponse(
        Long orderId,
        String paymentId,
        PaymentStatus status,
        Long amountCents,
        String currency,
        String checkoutUrl,
        String stripeCheckoutSessionId
) {
}
