package com.ecommerce.PaymentService.controller;

import com.ecommerce.PaymentService.service.StripeWebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentWebhookController {

    private final StripeWebhookService stripeWebhookService;

    @PostMapping("/webhooks/stripe")
    public ResponseEntity<Void> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String stripeSignature) {
        stripeWebhookService.handle(payload, stripeSignature);
        return ResponseEntity.ok().build();
    }
}
