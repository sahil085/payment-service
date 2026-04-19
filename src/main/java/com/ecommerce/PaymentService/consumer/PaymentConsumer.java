package com.ecommerce.PaymentService.consumer;

import com.ecommerce.PaymentService.entity.Payment;
import com.ecommerce.PaymentService.exception.PaymentProcessingException;
import com.ecommerce.PaymentService.producer.PaymentEventPublisher;
import com.ecommerce.PaymentService.service.PaymentService;
import com.ecommerce.eventDTO.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentConsumer {

    private static final String CORRELATION_ID = "X-Correlation-Id";

    private final PaymentService service;
    private final PaymentEventPublisher publisher;

    @KafkaListener(topics = "inventory-success", groupId = "payment-group")
    public void consume(OrderEvent event) {
        if (event.getCorrelationId() != null) {
            MDC.put(CORRELATION_ID, event.getCorrelationId());
        }

        log.info("Received inventory-success for orderId={}", event.getOrderId());

        try {
            Payment payment = service.createCheckoutSession(event);
            publisher.publishInitiated(event, payment);
        } catch (PaymentProcessingException | IllegalArgumentException ex) {
            log.error("Payment initiation failed for orderId={}", event.getOrderId(), ex);
            publisher.publishFailed(event, ex.getMessage());
        } finally {
            MDC.clear();
        }
    }
}
