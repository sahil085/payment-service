package com.ecommerce.PaymentService.config;

import com.stripe.Stripe;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(StripeProperties.class)
public class StripeConfig {

    private final StripeProperties properties;

    @PostConstruct
    void configureStripe() {
        if (StringUtils.hasText(properties.secretKey())) {
            Stripe.apiKey = properties.secretKey();
        }
    }
}
