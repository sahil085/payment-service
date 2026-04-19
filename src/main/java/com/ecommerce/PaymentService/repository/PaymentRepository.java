package com.ecommerce.PaymentService.repository;

import com.ecommerce.PaymentService.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderId(Long orderId);

    Optional<Payment> findTopByOrderIdOrderByIdDesc(Long orderId);

    Optional<Payment> findByStripeCheckoutSessionId(String stripeCheckoutSessionId);

    Optional<Payment> findByStripePaymentIntentId(String stripePaymentIntentId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    boolean existsByTransactionId(String transactionId);
}
