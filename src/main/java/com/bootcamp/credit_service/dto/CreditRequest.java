package com.bootcamp.credit_service.dto;

import com.bootcamp.credit_service.model.CreditType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CreditRequest (
        @NotBlank String customerId,
        @NotNull CreditType creditType,
        @NotNull @Positive BigDecimal creditLimit
) {
}
