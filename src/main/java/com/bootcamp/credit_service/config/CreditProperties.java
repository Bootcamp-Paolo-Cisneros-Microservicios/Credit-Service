package com.bootcamp.credit_service.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "credit")
public record CreditProperties(
        Integer paymentTermDays
) {
}
