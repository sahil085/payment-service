package com.ecommerce.PaymentService.producer;

import com.ecommerce.PaymentService.entity.Payment;
import com.ecommerce.eventDTO.OrderEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishInitiated(OrderEvent source, Payment payment) {
        OrderEvent event = enrich(source, payment);
        event.setStatus("PAYMENT_INITIATED");
        kafkaTemplate.send("payment-initiated", event);
        log.info("Published payment-initiated for orderId={} session={}",
                payment.getOrderId(), payment.getStripeCheckoutSessionId());
    }

    public void publishSuccess(OrderEvent source, Payment payment) {
        OrderEvent event = enrich(source, payment);
        event.setStatus("PAYMENT_SUCCESS");
        kafkaTemplate.send("payment-success", event);
        log.info("Published payment-success for orderId={} intent={}",
                payment.getOrderId(), payment.getStripePaymentIntentId());
    }

    public void publishFailed(OrderEvent source, Payment payment, String reason) {
        OrderEvent event = enrich(source, payment);
        event.setStatus("PAYMENT_FAILED");
        event.setFailureReason(reason);
        kafkaTemplate.send("payment-failed", event);
        log.info("Published payment-failed for orderId={} reason={}", payment.getOrderId(), reason);
    }

    public void publishFailed(OrderEvent event, String reason) {
        event.setStatus("PAYMENT_FAILED");
        event.setFailureReason(reason);
        kafkaTemplate.send("payment-failed", event);
        log.info("Published payment-failed for orderId={} reason={}", event.getOrderId(), reason);
    }

    private OrderEvent enrich(OrderEvent source, Payment payment) {
        OrderEvent event = source == null ? new OrderEvent() : source;
        event.setOrderId(payment.getOrderId());
        event.setUser(payment.getUser());
        event.setTotalAmount(payment.getAmount());
        event.setAmountCents(payment.getAmountCents());
        event.setCurrency(payment.getCurrency());
        event.setPaymentId(payment.getTransactionId());
        event.setPaymentUrl(payment.getCheckoutUrl());
        event.setStripeCheckoutSessionId(payment.getStripeCheckoutSessionId());
        event.setStripePaymentIntentId(payment.getStripePaymentIntentId());
        return event;
    }
}
