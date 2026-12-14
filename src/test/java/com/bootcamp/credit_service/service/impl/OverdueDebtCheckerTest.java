package com.bootcamp.credit_service.service.impl;

import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.model.enums.CreditType;
import com.bootcamp.credit_service.repository.CreditRepository;
import io.reactivex.rxjava3.core.Flowable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OverdueDebtCheckerTest {

    private static final String CUSTOMER_ID = "customer-1";

    @Mock
    private CreditRepository creditRepository;

    @InjectMocks
    private OverdueDebtChecker overdueDebtChecker;

    @Test
    void isOverdue_whenBalanceIsPositiveAndDueDateIsInThePast_returnsTrue() {
        Credit credit = credit(new BigDecimal("100.00"), LocalDate.now().minusDays(1));

        assertThat(overdueDebtChecker.isOverdue(credit)).isTrue();
    }

    @Test
    void isOverdue_whenDueDateIsToday_returnsFalse() {
        Credit credit = credit(new BigDecimal("100.00"), LocalDate.now());

        assertThat(overdueDebtChecker.isOverdue(credit)).isFalse();
    }

    @Test
    void isOverdue_whenDueDateIsInTheFuture_returnsFalse() {
        Credit credit = credit(new BigDecimal("100.00"), LocalDate.now().plusDays(1));

        assertThat(overdueDebtChecker.isOverdue(credit)).isFalse();
    }

    @Test
    void isOverdue_whenBalanceIsZero_returnsFalse() {
        Credit credit = credit(BigDecimal.ZERO, LocalDate.now().minusDays(10));

        assertThat(overdueDebtChecker.isOverdue(credit)).isFalse();
    }

    @Test
    void isOverdue_whenDueDateIsNull_returnsFalse() {
        Credit credit = credit(new BigDecimal("100.00"), null);

        assertThat(overdueDebtChecker.isOverdue(credit)).isFalse();
    }

    @Test
    void hasOverdueDebt_whenAnyCreditIsOverdue_returnsTrue() {
        Credit upToDate = credit(new BigDecimal("50.00"), LocalDate.now().plusDays(5));
        Credit overdue = credit(new BigDecimal("80.00"), LocalDate.now().minusDays(3));
        when(creditRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.just(upToDate, overdue));

        overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)
                .test()
                .assertNoErrors()
                .assertValue(true);
    }

    @Test
    void hasOverdueDebt_whenNoCreditIsOverdue_returnsFalse() {
        Credit upToDate = credit(new BigDecimal("50.00"), LocalDate.now().plusDays(5));
        Credit paidOff = credit(BigDecimal.ZERO, LocalDate.now().minusDays(3));
        Credit dueToday = credit(new BigDecimal("20.00"), LocalDate.now());
        when(creditRepository.findByCustomerId(CUSTOMER_ID))
                .thenReturn(Flowable.just(upToDate, paidOff, dueToday));

        overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)
                .test()
                .assertNoErrors()
                .assertValue(false);
    }

    @Test
    void hasOverdueDebt_whenCustomerHasNoCredits_returnsFalse() {
        when(creditRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.empty());

        overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)
                .test()
                .assertNoErrors()
                .assertValue(false);
    }

    @Test
    void hasOverdueDebt_whenRepositoryFails_propagatesError() {
        RuntimeException dbError = new RuntimeException("Database unavailable");
        when(creditRepository.findByCustomerId(CUSTOMER_ID)).thenReturn(Flowable.error(dbError));

        overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)
                .test()
                .assertError(dbError);
    }

    private static Credit credit(BigDecimal outstandingBalance, LocalDate dueDate) {
        return Credit.builder()
                .id("credit-1")
                .customerId(CUSTOMER_ID)
                .creditType(CreditType.CREDIT_CARD)
                .creditLimit(new BigDecimal("1000.00"))
                .outStandingBalance(outstandingBalance)
                .dueDate(dueDate)
                .build();
    }
}
