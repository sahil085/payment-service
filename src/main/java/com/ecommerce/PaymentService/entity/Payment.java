package com.ecommerce.PaymentService.entity;

import com.ecommerce.PaymentService.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "payments",
        indexes = {
                @Index(name = "idx_payment_order_id", columnList = "orderId"),
                @Index(name = "idx_payment_stripe_session", columnList = "stripeCheckoutSessionId"),
                @Index(name = "idx_payment_stripe_intent", columnList = "stripePaymentIntentId")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private String user;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false)
    private Long amountCents;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(nullable = false, unique = true)
    private String idempotencyKey;

    @Column(unique = true)
    private String transactionId;

    @Column(unique = true)
    private String stripeCheckoutSessionId;

    @Column(unique = true)
    private String stripePaymentIntentId;

    @Column(length = 2048)
    private String checkoutUrl;

    private String failureCode;

    @Column(length = 1024)
    private String failureMessage;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String orderEventPayload;
}
