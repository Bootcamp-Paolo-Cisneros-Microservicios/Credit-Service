package com.bootcamp.credit_service.dto;

import com.bootcamp.credit_service.model.CreditType;

import java.math.BigDecimal;

public record CreditBalanceResponse(
        String creditId,
        CreditType creditType,
        BigDecimal creditLimit,
        BigDecimal outStandingBalance,
        BigDecimal availableCredit
) {
}
