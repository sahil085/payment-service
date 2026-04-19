package com.ecommerce.PaymentService.exception;

import com.ecommerce.PaymentService.dto.PaymentErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PaymentProcessingException.class)
    ResponseEntity<PaymentErrorResponse> handlePaymentError(PaymentProcessingException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new PaymentErrorResponse("PAYMENT_PROCESSING_FAILED", ex.getMessage(), LocalDateTime.now()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<PaymentErrorResponse> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(new PaymentErrorResponse("BAD_REQUEST", ex.getMessage(), LocalDateTime.now()));
    }
}
