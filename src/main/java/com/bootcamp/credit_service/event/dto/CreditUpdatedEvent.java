package com.bootcamp.credit_service.event.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CreditUpdatedEvent(
        String creditId,
        String customerId,
        BigDecimal outstandingBalance,
        LocalDate dueDate,
        boolean deleted
) {
}
