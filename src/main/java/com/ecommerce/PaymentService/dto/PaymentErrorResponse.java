package com.ecommerce.PaymentService.dto;

import java.time.LocalDateTime;

public record PaymentErrorResponse(
        String code,
        String message,
        LocalDateTime timestamp
) {
}
