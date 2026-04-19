package com.ecommerce.PaymentService.repository;

import com.ecommerce.PaymentService.entity.ProcessedWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedWebhookEventRepository extends JpaRepository<ProcessedWebhookEvent, Long> {

    boolean existsByStripeEventId(String stripeEventId);
}
