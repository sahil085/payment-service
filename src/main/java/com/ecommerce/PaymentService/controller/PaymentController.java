package com.ecommerce.PaymentService.controller;

import com.ecommerce.PaymentService.dto.CheckoutSessionResponse;
import com.ecommerce.PaymentService.entity.Payment;
import com.ecommerce.PaymentService.service.PaymentService;
import com.ecommerce.eventDTO.OrderEvent;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/checkout-sessions")
    public ResponseEntity<CheckoutSessionResponse> createCheckoutSession(@Valid @RequestBody OrderEvent event) {
        Payment payment = paymentService.createCheckoutSession(event);
        return ResponseEntity.ok(paymentService.toResponse(payment));
    }
}
