package com.ecommerce.PaymentService.service;

import com.ecommerce.PaymentService.config.StripeProperties;
import com.ecommerce.PaymentService.dto.CheckoutSessionResponse;
import com.ecommerce.PaymentService.entity.Payment;
import com.ecommerce.PaymentService.enums.PaymentStatus;
import com.ecommerce.PaymentService.exception.PaymentProcessingException;
import com.ecommerce.PaymentService.repository.PaymentRepository;
import com.ecommerce.eventDTO.OrderEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.checkout.SessionCreateParams;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private static final BigDecimal MINOR_UNITS = BigDecimal.valueOf(100);

    private final PaymentRepository repo;
    private final StripeProperties stripeProperties;
    private final ObjectMapper objectMapper;

    @Transactional
    public Payment createCheckoutSession(OrderEvent event) {
        validateOrderEvent(event);

        return repo.findTopByOrderIdOrderByIdDesc(event.getOrderId())
                .filter(existing -> existing.getStatus() == PaymentStatus.CHECKOUT_SESSION_CREATED
                        || existing.getStatus() == PaymentStatus.PROCESSING
                        || existing.getStatus() == PaymentStatus.SUCCEEDED)
                .orElseGet(() -> createNewCheckoutSession(event));
    }

    public CheckoutSessionResponse toResponse(Payment payment) {
        return CheckoutSessionResponse.builder()
                .orderId(payment.getOrderId())
                .paymentId(payment.getTransactionId())
                .status(payment.getStatus())
                .amountCents(payment.getAmountCents())
                .currency(payment.getCurrency())
                .checkoutUrl(payment.getCheckoutUrl())
                .stripeCheckoutSessionId(payment.getStripeCheckoutSessionId())
                .build();
    }

    public OrderEvent readStoredOrderEvent(Payment payment) {
        if (!StringUtils.hasText(payment.getOrderEventPayload())) {
            return minimalEvent(payment);
        }
        try {
            return objectMapper.readValue(payment.getOrderEventPayload(), OrderEvent.class);
        } catch (JsonProcessingException ex) {
            log.warn("Could not read stored order event for orderId={}", payment.getOrderId(), ex);
            return minimalEvent(payment);
        }
    }

    @Transactional
    public Payment markSucceeded(Payment payment, String stripePaymentIntentId) {
        payment.setStatus(PaymentStatus.SUCCEEDED);
        payment.setStripePaymentIntentId(firstNonBlank(payment.getStripePaymentIntentId(), stripePaymentIntentId));
        payment.setFailureCode(null);
        payment.setFailureMessage(null);
        return repo.save(payment);
    }

    @Transactional
    public Payment markFailed(Payment payment, String code, String message) {
        payment.setStatus(PaymentStatus.FAILED);
        payment.setFailureCode(code);
        payment.setFailureMessage(message);
        return repo.save(payment);
    }

    @Transactional
    public Payment markProcessing(Payment payment, String stripePaymentIntentId) {
        payment.setStatus(PaymentStatus.PROCESSING);
        payment.setStripePaymentIntentId(firstNonBlank(payment.getStripePaymentIntentId(), stripePaymentIntentId));
        return repo.save(payment);
    }

    @Transactional
    public Payment markRefunded(Payment payment) {
        payment.setStatus(PaymentStatus.REFUNDED);
        return repo.save(payment);
    }

    @Transactional
    public Payment markDisputed(Payment payment) {
        payment.setStatus(PaymentStatus.DISPUTED);
        return repo.save(payment);
    }

    public Payment findByCheckoutSessionId(String sessionId) {
        return repo.findByStripeCheckoutSessionId(sessionId)
                .orElseThrow(() -> new PaymentProcessingException("Payment not found for Stripe session " + sessionId));
    }

    public Payment findByPaymentIntentId(String paymentIntentId) {
        return repo.findByStripePaymentIntentId(paymentIntentId)
                .orElseThrow(() -> new PaymentProcessingException("Payment not found for Stripe payment intent " + paymentIntentId));
    }

    public Payment findByPaymentIntentIdOrOrderId(String paymentIntentId, String orderId) {
        return repo.findByStripePaymentIntentId(paymentIntentId)
                .or(() -> StringUtils.hasText(orderId) ? repo.findByOrderId(Long.valueOf(orderId)) : java.util.Optional.empty())
                .orElseThrow(() -> new PaymentProcessingException("Payment not found for Stripe payment intent " + paymentIntentId));
    }

    private Payment createNewCheckoutSession(OrderEvent event) {
        assertStripeConfigured();

        BigDecimal amount = resolveAmount(event);
        long amountCents = toAmountCents(amount);
        String currency = StringUtils.hasText(event.getCurrency()) ? event.getCurrency().toLowerCase() : stripeProperties.currency();
        String transactionId = UUID.randomUUID().toString();
        String idempotencyKey = "checkout-session-order-" + event.getOrderId() + "-attempt-" + transactionId;
        Payment payment = Payment.builder()
                .orderId(event.getOrderId())
                .user(event.getUser())
                .amount(amount)
                .amountCents(amountCents)
                .currency(currency)
                .status(PaymentStatus.INITIATED)
                .idempotencyKey(idempotencyKey)
                .transactionId(transactionId)
                .orderEventPayload(writeOrderEvent(event))
                .build();

        payment = repo.save(payment);

        try {
            Session session = Session.create(buildCheckoutSessionParams(event, payment),
                    RequestOptions.builder().setIdempotencyKey(idempotencyKey).build());

            payment.setStripeCheckoutSessionId(session.getId());
            payment.setStripePaymentIntentId(session.getPaymentIntent());
            payment.setCheckoutUrl(session.getUrl());
            payment.setStatus(PaymentStatus.CHECKOUT_SESSION_CREATED);

            return repo.save(payment);
        } catch (StripeException ex) {
            payment.setStatus(PaymentStatus.FAILED);
            payment.setFailureCode(ex.getCode());
            payment.setFailureMessage(ex.getMessage());
            repo.save(payment);
            throw new PaymentProcessingException("Stripe checkout session creation failed: " + ex.getMessage(), ex);
        }
    }

    private SessionCreateParams buildCheckoutSessionParams(OrderEvent event, Payment payment) {
        Map<String, String> metadata = Map.of(
                "orderId", String.valueOf(payment.getOrderId()),
                "paymentId", payment.getTransactionId(),
                "user", payment.getUser(),
                "correlationId", event.getCorrelationId() == null ? "" : event.getCorrelationId()
        );

        return SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(resolveUrl(stripeProperties.successUrl(), event.getOrderId()))
                .setCancelUrl(resolveUrl(stripeProperties.cancelUrl(), event.getOrderId()))
                .setCustomerCreation(SessionCreateParams.CustomerCreation.ALWAYS)
                .setBillingAddressCollection(SessionCreateParams.BillingAddressCollection.REQUIRED)
                .setNameCollection(SessionCreateParams.NameCollection.builder()
                        .setIndividual(SessionCreateParams.NameCollection.Individual.builder()
                                .setEnabled(true)
                                .setOptional(false)
                                .build())
                        .build())
                .setShippingAddressCollection(SessionCreateParams.ShippingAddressCollection.builder()
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.US)
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.GB)
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.AE)
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.SG)
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.CA)
                        .addAllowedCountry(SessionCreateParams.ShippingAddressCollection.AllowedCountry.AU)
                        .build())
                .putAllMetadata(metadata)
                .setClientReferenceId(String.valueOf(payment.getOrderId()))
                .setPaymentIntentData(SessionCreateParams.PaymentIntentData.builder()
                        .putAllMetadata(metadata)
                        .setDescription("E-commerce order #" + payment.getOrderId())
                        .build())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setQuantity(1L)
                        .setPriceData(SessionCreateParams.LineItem.PriceData.builder()
                                .setCurrency(payment.getCurrency())
                                .setUnitAmount(payment.getAmountCents())
                                .setProductData(SessionCreateParams.LineItem.PriceData.ProductData.builder()
                                        .setName("Order #" + payment.getOrderId())
                                        .build())
                                .build())
                        .build())
                .build();
    }

    private void validateOrderEvent(OrderEvent event) {
        if (event == null || event.getOrderId() == null) {
            throw new IllegalArgumentException("orderId is required to initiate payment");
        }
        if (!StringUtils.hasText(event.getUser())) {
            throw new IllegalArgumentException("user is required to initiate payment");
        }
    }

    private BigDecimal resolveAmount(OrderEvent event) {
        if (event.getAmountCents() != null && event.getAmountCents() > 0) {
            return BigDecimal.valueOf(event.getAmountCents()).divide(MINOR_UNITS, 2, RoundingMode.HALF_UP);
        }
        if (event.getTotalAmount() != null && event.getTotalAmount().compareTo(BigDecimal.ZERO) > 0) {
            return event.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
        }
        if (event.getItems() == null || event.getItems().isEmpty()) {
            throw new IllegalArgumentException("totalAmount or order items are required to calculate payment amount");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (OrderEvent.Item item : event.getItems()) {
            total = total.add(BigDecimal.valueOf(100).multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private long toAmountCents(BigDecimal amount) {
        long cents = amount.multiply(MINOR_UNITS).setScale(0, RoundingMode.HALF_UP).longValueExact();
        if (cents <= 0) {
            throw new IllegalArgumentException("payment amount must be greater than zero");
        }
        return cents;
    }

    private String resolveUrl(String template, Long orderId) {
        return template
                .replace("{ORDER_ID}", String.valueOf(orderId))
                .replace("{CHECKOUT_SESSION_ID}", "{CHECKOUT_SESSION_ID}");
    }

    private String writeOrderEvent(OrderEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException ex) {
            throw new PaymentProcessingException("Could not store payment event payload", ex);
        }
    }

    private void assertStripeConfigured() {
        if (!StringUtils.hasText(stripeProperties.secretKey())) {
            throw new PaymentProcessingException("Stripe secret key is not configured");
        }
    }

    private OrderEvent minimalEvent(Payment payment) {
        return OrderEvent.builder()
                .orderId(payment.getOrderId())
                .user(payment.getUser())
                .totalAmount(payment.getAmount())
                .amountCents(payment.getAmountCents())
                .currency(payment.getCurrency())
                .paymentId(payment.getTransactionId())
                .paymentUrl(payment.getCheckoutUrl())
                .stripeCheckoutSessionId(payment.getStripeCheckoutSessionId())
                .stripePaymentIntentId(payment.getStripePaymentIntentId())
                .build();
    }

    private String firstNonBlank(String current, String replacement) {
        return StringUtils.hasText(current) ? current : replacement;
    }
}
