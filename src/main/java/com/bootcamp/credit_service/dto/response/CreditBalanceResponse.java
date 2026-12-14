package com.bootcamp.credit_service.dto.response;

import com.bootcamp.credit_service.model.enums.CreditType;

import java.math.BigDecimal;

public record CreditBalanceResponse(
        String creditId,
        CreditType creditType,
        BigDecimal creditLimit,
        BigDecimal outStandingBalance,
        BigDecimal availableCredit
) {
}
