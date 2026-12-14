package com.bootcamp.credit_service.dto.response;

import com.bootcamp.credit_service.model.enums.CreditType;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreditResponse(
        String id,
        String customerId,
        CreditType creditType,
        BigDecimal creditLimit,
        BigDecimal outStandingBalance,
        LocalDate dueDate
) {
}
