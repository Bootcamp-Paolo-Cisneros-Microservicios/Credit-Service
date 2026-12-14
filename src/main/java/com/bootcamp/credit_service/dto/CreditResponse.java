package com.bootcamp.credit_service.dto;

import com.bootcamp.credit_service.model.CreditType;

import java.math.BigDecimal;

public record CreditResponse(
        String id,
        String customerId,
        CreditType creditType,
        BigDecimal creditLimit,
        BigDecimal outStandingBalance
) {
}
