package com.ecommerce.PaymentService.service;

import com.ecommerce.PaymentService.config.StripeProperties;
import com.ecommerce.PaymentService.entity.Payment;
import com.ecommerce.PaymentService.entity.ProcessedWebhookEvent;
import com.ecommerce.PaymentService.enums.PaymentStatus;
import com.ecommerce.PaymentService.exception.PaymentProcessingException;
import com.ecommerce.PaymentService.producer.PaymentEventPublisher;
import com.ecommerce.PaymentService.repository.ProcessedWebhookEventRepository;
import com.ecommerce.eventDTO.OrderEvent;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Charge;
import com.stripe.model.Dispute;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeWebhookService {

    private final StripeProperties stripeProperties;
    private final ProcessedWebhookEventRepository processedWebhookEventRepository;
    private final PaymentService paymentService;
    private final PaymentEventPublisher publisher;

    @Transactional
    public void handle(String payload, String stripeSignature) {
        Event event = parseAndVerify(payload, stripeSignature);
        log.info("Received Stripe webhook eventId={} type={}", event.getId(), event.getType());
        if (processedWebhookEventRepository.existsByStripeEventId(event.getId())) {
            log.info("Skipping duplicate Stripe webhook eventId={} type={}", event.getId(), event.getType());
            return;
        }

        StripeObject stripeObject = deserializeEventObject(event);

        switch (event.getType()) {
            case "checkout.session.completed" -> handleCheckoutCompleted((Session) stripeObject);
            case "checkout.session.expired" -> handleCheckoutExpired((Session) stripeObject);
            case "payment_intent.succeeded" -> handlePaymentIntentSucceeded((PaymentIntent) stripeObject);
            case "payment_intent.payment_failed" -> handlePaymentIntentFailed((PaymentIntent) stripeObject);
            case "charge.refunded" -> handleChargeRefunded((Charge) stripeObject);
            case "charge.dispute.created" -> handleDisputeCreated((Dispute) stripeObject);
            default -> log.info("Ignoring Stripe webhook eventId={} type={}", event.getId(), event.getType());
        }

        log.info("Stored processed Stripe webhook eventId={} type={}", event.getId(), event.getType());

        processedWebhookEventRepository.save(ProcessedWebhookEvent.builder()
                .stripeEventId(event.getId())
                .eventType(event.getType())
                .processedAt(LocalDateTime.now())
                .build());
    }

    private StripeObject deserializeEventObject(Event event) {
        return event.getDataObjectDeserializer().getObject()
                .orElseGet(() -> {
                    try {
                        log.warn("Using unsafe Stripe webhook deserialization for eventId={} type={}. Check Stripe API version alignment.",
                                event.getId(), event.getType());
                        return event.getDataObjectDeserializer().deserializeUnsafe();
                    } catch (EventDataObjectDeserializationException ex) {
                        throw new PaymentProcessingException("Could not deserialize Stripe webhook " + event.getId(), ex);
                    }
                });
    }


    private Event parseAndVerify(String payload, String stripeSignature) {
        if (!StringUtils.hasText(stripeProperties.webhookSecret())) {
            throw new PaymentProcessingException("Stripe webhook secret is not configured");
        }
        try {
            return Webhook.constructEvent(payload, stripeSignature, stripeProperties.webhookSecret());
        } catch (SignatureVerificationException ex) {
            throw new PaymentProcessingException("Invalid Stripe webhook signature", ex);
        }
    }

    private void handleCheckoutCompleted(Session session) {
        log.info("Handling checkout.session.completed sessionId={} paymentStatus={} paymentIntent={}",
                session.getId(), session.getPaymentStatus(), session.getPaymentIntent());
        Payment payment = paymentService.findByCheckoutSessionId(session.getId());
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            log.info("Payment already succeeded for orderId={} session={}", payment.getOrderId(), session.getId());
            return;
        }
        Payment updated = paymentService.markProcessing(payment, session.getPaymentIntent());
        log.info("Checkout session completed for orderId={} session={}", updated.getOrderId(), session.getId());

        if ("paid".equalsIgnoreCase(session.getPaymentStatus())) {
            Payment succeeded = paymentService.markSucceeded(updated, session.getPaymentIntent());
            publisher.publishSuccess(paymentService.readStoredOrderEvent(succeeded), succeeded);
        }
    }

    private void handleCheckoutExpired(Session session) {
        Payment payment = paymentService.findByCheckoutSessionId(session.getId());
        Payment failed = paymentService.markFailed(payment, "checkout_session_expired", "Customer did not complete checkout before session expiry");
        publisher.publishFailed(paymentService.readStoredOrderEvent(failed), failed, "Checkout session expired");
    }

    private void handlePaymentIntentSucceeded(PaymentIntent paymentIntent) {
        log.info("Handling payment_intent.succeeded intentId={} orderId={}",
                paymentIntent.getId(), paymentIntent.getMetadata().get("orderId"));
        Payment payment = paymentService.findByPaymentIntentIdOrOrderId(paymentIntent.getId(), paymentIntent.getMetadata().get("orderId"));
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            log.info("Payment already succeeded for orderId={} intent={}", payment.getOrderId(), paymentIntent.getId());
            return;
        }
        Payment succeeded = paymentService.markSucceeded(payment, paymentIntent.getId());
        publisher.publishSuccess(paymentService.readStoredOrderEvent(succeeded), succeeded);
    }

    private void handlePaymentIntentFailed(PaymentIntent paymentIntent) {
        Payment payment = paymentService.findByPaymentIntentIdOrOrderId(paymentIntent.getId(), paymentIntent.getMetadata().get("orderId"));
        String code = paymentIntent.getLastPaymentError() == null ? "payment_failed" : paymentIntent.getLastPaymentError().getCode();
        String message = paymentIntent.getLastPaymentError() == null ? "Payment failed" : paymentIntent.getLastPaymentError().getMessage();
        Payment failed = paymentService.markFailed(payment, code, message);
        publisher.publishFailed(paymentService.readStoredOrderEvent(failed), failed, message);
    }

    private void handleChargeRefunded(Charge charge) {
        if (!StringUtils.hasText(charge.getPaymentIntent())) {
            return;
        }
        Payment payment = paymentService.findByPaymentIntentId(charge.getPaymentIntent());
        paymentService.markRefunded(payment);
        log.info("Marked payment refunded orderId={} charge={}", payment.getOrderId(), charge.getId());
    }

    private void handleDisputeCreated(Dispute dispute) {
        if (!StringUtils.hasText(dispute.getPaymentIntent())) {
            return;
        }
        Payment payment = paymentService.findByPaymentIntentId(dispute.getPaymentIntent());
        paymentService.markDisputed(payment);
        log.warn("Marked payment disputed orderId={} dispute={}", payment.getOrderId(), dispute.getId());
    }
}
