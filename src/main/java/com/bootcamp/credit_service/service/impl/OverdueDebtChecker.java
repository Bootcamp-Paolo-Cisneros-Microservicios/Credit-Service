package com.bootcamp.credit_service.service.impl;

import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.repository.CreditRepository;
import io.reactivex.rxjava3.core.Single;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

@Component
@RequiredArgsConstructor
public class OverdueDebtChecker {

    private final CreditRepository creditRepository;

    public boolean isOverdue(Credit credit) {
        return credit.getOutStandingBalance().compareTo(BigDecimal.ZERO) > 0
                && credit.getDueDate() != null
                && credit.getDueDate().isBefore(LocalDate.now());
    }

    public Single<Boolean> hasOverdueDebt(String customerId) {
        return creditRepository.findByCustomerId(customerId)
                .any(this::isOverdue);
    }
}
