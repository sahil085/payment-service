package com.ecommerce.PaymentService.enums;

public enum PaymentStatus {
    INITIATED,
    CHECKOUT_SESSION_CREATED,
    PROCESSING,
    REQUIRES_ACTION,
    SUCCEEDED,
    FAILED,
    CANCELLED,
    EXPIRED,
    REFUNDED,
    DISPUTED
}
