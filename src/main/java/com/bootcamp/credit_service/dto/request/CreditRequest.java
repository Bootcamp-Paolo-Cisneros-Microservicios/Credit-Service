package com.bootcamp.credit_service.dto.request;

import com.bootcamp.credit_service.model.enums.CreditType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreditRequest (
        @NotBlank String customerId,
        @NotNull CreditType creditType,
        @NotNull @Positive BigDecimal creditLimit,
        LocalDate dueDate
) {
}
