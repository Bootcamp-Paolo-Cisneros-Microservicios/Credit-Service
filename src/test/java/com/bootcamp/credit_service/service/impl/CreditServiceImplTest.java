package com.bootcamp.credit_service.service.impl;

import com.bootcamp.credit_service.client.customer.ResilientCustomerClient;
import com.bootcamp.credit_service.config.CreditProperties;
import com.bootcamp.credit_service.dto.response.CreditBalanceResponse;
import com.bootcamp.credit_service.dto.request.CreditRequest;
import com.bootcamp.credit_service.dto.response.CreditResponse;
import com.bootcamp.credit_service.dto.response.CustomerResponse;
import com.bootcamp.credit_service.event.publisher.CreditEventPublisher;
import com.bootcamp.credit_service.exception.custom.BusinessLogicException;
import com.bootcamp.credit_service.exception.custom.CreditNotFoundException;
import com.bootcamp.credit_service.mapper.CreditMapper;
import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.model.enums.CreditType;
import com.bootcamp.credit_service.model.enums.CustomerType;
import com.bootcamp.credit_service.repository.CreditRepository;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Maybe;
import io.reactivex.rxjava3.core.Single;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CreditServiceImplTest {

    private static final String CREDIT_ID = "credit-1";
    private static final String CUSTOMER_ID = "customer-1";
    private static final int PAYMENT_TERM_DAYS = 30;
    private static final LocalDate DUE_DATE = LocalDate.now().plusMonths(3);

    @Mock
    private CreditRepository creditRepository;

    @Mock
    private ResilientCustomerClient customerClient;

    @Mock
    private OverdueDebtChecker overdueDebtChecker;

    @Mock
    private CreditEventPublisher creditEventPublisher;

    @Captor
    private ArgumentCaptor<Credit> creditCaptor;

    private final CreditMapper creditMapper = Mappers.getMapper(CreditMapper.class);

    private CreditServiceImpl creditService;

    @BeforeEach
    void setUp() {
        creditService = new CreditServiceImpl(creditRepository, creditMapper, customerClient,
                overdueDebtChecker, creditEventPublisher, new CreditProperties(PAYMENT_TERM_DAYS));
    }

    @Test
    void create_whenCustomerHasOverdueDebt_returnsBusinessError() {
        when(overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)).thenReturn(Single.just(true));

        creditService.create(request(CreditType.LOAN, "5000.00", DUE_DATE))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Customer has overdue debt"));

        verifyNoInteractions(customerClient, creditEventPublisher);
        verify(creditRepository, never()).save(any(Credit.class));
    }

    @Test
    void create_whenDueDateIsInThePast_returnsBusinessErrorWithoutCallingOtherServices() {
        creditService.create(request(CreditType.LOAN, "5000.00", LocalDate.now().minusDays(1)))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Due date cannot be in the past"));

        verifyNoInteractions(overdueDebtChecker, customerClient, creditRepository, creditEventPublisher);
    }

    @Test
    void create_whenDueDateIsToday_acceptsTheCredit() {
        givenNoOverdueDebt();
        givenCustomerOfType(CustomerType.BUSINESS);
        givenSaveAssignsId();
        givenPublishSucceeds();
        LocalDate today = LocalDate.now();

        creditService.create(request(CreditType.CREDIT_CARD, "3000.00", today))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.dueDate().equals(today));
    }

    @Test
    void create_whenPersonalCustomerRequestsFirstLoan_savesLoanWithFullBalanceAndPublishesEvent() {
        givenNoOverdueDebt();
        givenCustomerOfType(CustomerType.PERSONAL);
        when(creditRepository.existsByCustomerIdAndCreditType(CUSTOMER_ID, CreditType.LOAN))
                .thenReturn(Single.just(false));
        givenSaveAssignsId();
        givenPublishSucceeds();

        creditService.create(request(CreditType.LOAN, "5000.00", DUE_DATE))
                .test()
                .assertNoErrors()
                .assertValue(new CreditResponse(CREDIT_ID, CUSTOMER_ID, CreditType.LOAN,
                        new BigDecimal("5000.00"), new BigDecimal("5000.00"), DUE_DATE));

        verify(creditEventPublisher).publishCreditUpdated(creditCaptor.capture(), eq(false));
        assertThat(creditCaptor.getValue().getId()).isEqualTo(CREDIT_ID);
    }

    @ParameterizedTest
    @EnumSource(value = CustomerType.class, names = {"PERSONAL", "VIP"})
    void create_whenPersonalCustomerAlreadyHasLoan_returnsBusinessError(CustomerType customerType) {
        givenNoOverdueDebt();
        givenCustomerOfType(customerType);
        when(creditRepository.existsByCustomerIdAndCreditType(CUSTOMER_ID, CreditType.LOAN))
                .thenReturn(Single.just(true));

        creditService.create(request(CreditType.LOAN, "5000.00", DUE_DATE))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Personal customers can only have one loan"));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @ParameterizedTest
    @EnumSource(value = CustomerType.class, names = {"BUSINESS", "PYME"})
    void create_whenBusinessCustomerRequestsLoan_skipsSingleLoanRule(CustomerType customerType) {
        givenNoOverdueDebt();
        givenCustomerOfType(customerType);
        givenSaveAssignsId();
        givenPublishSucceeds();

        creditService.create(request(CreditType.LOAN, "20000.00", DUE_DATE))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.creditType() == CreditType.LOAN
                        && response.outStandingBalance().compareTo(new BigDecimal("20000.00")) == 0);

        verify(creditRepository, never()).existsByCustomerIdAndCreditType(anyString(), any(CreditType.class));
        verify(creditEventPublisher).publishCreditUpdated(any(Credit.class), eq(false));
    }

    @Test
    void create_whenPersonalCustomerRequestsCreditCard_savesWithZeroBalanceAndSkipsSingleLoanRule() {
        givenNoOverdueDebt();
        givenCustomerOfType(CustomerType.PERSONAL);
        givenSaveAssignsId();
        givenPublishSucceeds();

        creditService.create(request(CreditType.CREDIT_CARD, "3000.00", DUE_DATE))
                .test()
                .assertNoErrors()
                .assertValue(new CreditResponse(CREDIT_ID, CUSTOMER_ID, CreditType.CREDIT_CARD,
                        new BigDecimal("3000.00"), BigDecimal.ZERO, DUE_DATE));

        verify(creditRepository, never()).existsByCustomerIdAndCreditType(anyString(), any(CreditType.class));
        verify(creditEventPublisher).publishCreditUpdated(any(Credit.class), eq(false));
    }

    @Test
    void create_whenDueDateIsNotProvided_defaultsToTodayPlusPaymentTerm() {
        givenNoOverdueDebt();
        givenCustomerOfType(CustomerType.BUSINESS);
        givenSaveAssignsId();
        givenPublishSucceeds();
        LocalDate earliestExpected = LocalDate.now().plusDays(PAYMENT_TERM_DAYS);

        CreditResponse response = creditService.create(request(CreditType.CREDIT_CARD, "3000.00", null))
                .test()
                .assertNoErrors()
                .values()
                .get(0);

        LocalDate latestExpected = LocalDate.now().plusDays(PAYMENT_TERM_DAYS);
        assertThat(response.dueDate()).isBetween(earliestExpected, latestExpected);
    }

    @Test
    void create_whenCustomerDoesNotExist_returnsBusinessError() {
        givenNoOverdueDebt();
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.error(
                WebClientResponseException.create(HttpStatus.NOT_FOUND, "Not Found",
                        new HttpHeaders(), new byte[0], null, null)));

        creditService.create(request(CreditType.LOAN, "5000.00", DUE_DATE))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Customer not found: " + CUSTOMER_ID));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void create_whenCustomerServiceFails_propagatesOriginalError() {
        givenNoOverdueDebt();
        WebClientResponseException serverError = WebClientResponseException.create(
                HttpStatus.INTERNAL_SERVER_ERROR, "Internal Server Error", new HttpHeaders(), new byte[0], null, null);
        when(customerClient.findById(CUSTOMER_ID)).thenReturn(Single.error(serverError));

        creditService.create(request(CreditType.LOAN, "5000.00", DUE_DATE))
                .test()
                .assertError(serverError);

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void create_whenSaveFails_propagatesErrorAndDoesNotPublishEvent() {
        givenNoOverdueDebt();
        givenCustomerOfType(CustomerType.BUSINESS);
        RuntimeException dbError = new RuntimeException("Database unavailable");
        when(creditRepository.save(any(Credit.class))).thenReturn(Single.error(dbError));

        creditService.create(request(CreditType.CREDIT_CARD, "3000.00", DUE_DATE))
                .test()
                .assertError(dbError);

        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void findAll_whenCreditsExist_returnsAllCreditsMapped() {
        Credit loan = credit(CreditType.LOAN, "5000.00", "4000.00");
        Credit card = credit(CreditType.CREDIT_CARD, "3000.00", "500.00");
        card.setId("credit-2");
        when(creditRepository.findAll()).thenReturn(Flowable.just(loan, card));

        creditService.findAll()
                .test()
                .assertComplete()
                .assertNoErrors()
                .assertValueCount(2)
                .assertValueAt(0, response -> CREDIT_ID.equals(response.id())
                        && response.creditType() == CreditType.LOAN)
                .assertValueAt(1, response -> "credit-2".equals(response.id())
                        && response.creditType() == CreditType.CREDIT_CARD);
    }

    @Test
    void findById_whenCreditExists_returnsResponse() {
        givenExistingCredit(credit(CreditType.LOAN, "5000.00", "4000.00"));

        creditService.findById(CREDIT_ID)
                .test()
                .assertNoErrors()
                .assertValue(new CreditResponse(CREDIT_ID, CUSTOMER_ID, CreditType.LOAN,
                        new BigDecimal("5000.00"), new BigDecimal("4000.00"), DUE_DATE));
    }

    @Test
    void findById_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.findById(CREDIT_ID)
                .test()
                .assertError(CreditNotFoundException.class)
                .assertError(error -> error.getMessage().equals("Credit not found with id: " + CREDIT_ID));
    }

    @Test
    void findByCustomerId_whenCustomerHasCredits_returnsCustomerCredits() {
        when(creditRepository.findByCustomerId(CUSTOMER_ID))
                .thenReturn(Flowable.just(credit(CreditType.CREDIT_CARD, "3000.00", "500.00")));

        creditService.findByCustomerId(CUSTOMER_ID)
                .test()
                .assertComplete()
                .assertNoErrors()
                .assertValue(response -> CUSTOMER_ID.equals(response.customerId())
                        && CREDIT_ID.equals(response.id()));
    }

    @Test
    void getBalance_whenCreditCard_returnsAvailableCredit() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1200.00"));

        creditService.getBalance(CREDIT_ID)
                .test()
                .assertNoErrors()
                .assertValue(new CreditBalanceResponse(CREDIT_ID, CreditType.CREDIT_CARD,
                        new BigDecimal("3000.00"), new BigDecimal("1200.00"), new BigDecimal("1800.00")));
    }

    @Test
    void getBalance_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.getBalance(CREDIT_ID)
                .test()
                .assertError(CreditNotFoundException.class);
    }

    @Test
    void update_whenLimitIsNotLowerThanBalance_updatesLimitAndDueDateAndPublishesEvent() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1200.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();
        LocalDate newDueDate = DUE_DATE.plusMonths(1);
        CreditRequest updateRequest = new CreditRequest("other-customer", CreditType.LOAN,
                new BigDecimal("4000.00"), newDueDate);

        creditService.update(updateRequest, CREDIT_ID)
                .test()
                .assertNoErrors()
                .assertValue(new CreditResponse(CREDIT_ID, CUSTOMER_ID, CreditType.CREDIT_CARD,
                        new BigDecimal("4000.00"), new BigDecimal("1200.00"), newDueDate));

        verify(creditEventPublisher).publishCreditUpdated(any(Credit.class), eq(false));
    }

    @Test
    void update_whenDueDateIsNotProvided_keepsExistingDueDate() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1200.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.update(request(CreditType.CREDIT_CARD, "3500.00", null), CREDIT_ID)
                .test()
                .assertNoErrors()
                .assertValue(response -> DUE_DATE.equals(response.dueDate())
                        && response.creditLimit().compareTo(new BigDecimal("3500.00")) == 0);
    }

    @Test
    void update_whenLimitEqualsBalance_isAllowed() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1200.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.update(request(CreditType.CREDIT_CARD, "1200.00", DUE_DATE), CREDIT_ID)
                .test()
                .assertNoErrors()
                .assertValue(response -> response.creditLimit().compareTo(new BigDecimal("1200.00")) == 0);
    }

    @Test
    void update_whenLimitIsLowerThanBalance_returnsBusinessError() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1200.00"));

        creditService.update(request(CreditType.CREDIT_CARD, "1000.00", DUE_DATE), CREDIT_ID)
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage()
                        .equals("Credit limit cannot be lower than the outstanding balance"));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void update_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.update(request(CreditType.CREDIT_CARD, "3000.00", DUE_DATE), CREDIT_ID)
                .test()
                .assertError(CreditNotFoundException.class);

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void delete_whenCreditExists_deletesAndPublishesDeletedEvent() {
        Credit existing = credit(CreditType.LOAN, "5000.00", "0.00");
        givenExistingCredit(existing);
        when(creditRepository.delete(existing)).thenReturn(Completable.complete());
        when(creditEventPublisher.publishCreditUpdated(existing, true)).thenReturn(Completable.complete());

        creditService.delete(CREDIT_ID)
                .test()
                .assertComplete()
                .assertNoErrors();

        verify(creditRepository).delete(existing);
        verify(creditEventPublisher).publishCreditUpdated(existing, true);
    }

    @Test
    void delete_whenRepositoryFails_propagatesErrorAndDoesNotSendEvent() {
        Credit existing = credit(CreditType.LOAN, "5000.00", "0.00");
        givenExistingCredit(existing);
        RuntimeException dbError = new RuntimeException("Database unavailable");
        when(creditRepository.delete(existing)).thenReturn(Completable.error(dbError));
        AtomicBoolean eventSubscribed = new AtomicBoolean(false);
        when(creditEventPublisher.publishCreditUpdated(existing, true))
                .thenReturn(Completable.complete().doOnSubscribe(disposable -> eventSubscribed.set(true)));

        creditService.delete(CREDIT_ID)
                .test()
                .assertError(dbError);

        assertThat(eventSubscribed).isFalse();
    }

    @Test
    void delete_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.delete(CREDIT_ID)
                .test()
                .assertError(CreditNotFoundException.class);

        verify(creditRepository, never()).delete(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void pay_whenAmountIsWithinBalance_reducesBalanceAndPublishesEvent() {
        givenExistingCredit(credit(CreditType.LOAN, "5000.00", "4000.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.pay(CREDIT_ID, new BigDecimal("1500.00"))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.outStandingBalance().compareTo(new BigDecimal("2500.00")) == 0);

        verify(creditRepository).save(creditCaptor.capture());
        assertThat(creditCaptor.getValue().getOutStandingBalance()).isEqualByComparingTo("2500.00");
        verify(creditEventPublisher).publishCreditUpdated(any(Credit.class), eq(false));
    }

    @Test
    void pay_whenAmountEqualsBalance_leavesZeroBalance() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "800.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.pay(CREDIT_ID, new BigDecimal("800.00"))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.outStandingBalance().signum() == 0);
    }

    @Test
    void pay_whenAmountExceedsBalance_returnsBusinessError() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "800.00"));

        creditService.pay(CREDIT_ID, new BigDecimal("800.01"))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Payment exceeds the outstanding balance"));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void pay_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.pay(CREDIT_ID, new BigDecimal("100.00"))
                .test()
                .assertError(CreditNotFoundException.class);

        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void charge_whenCreditCardHasAvailableLimit_increasesBalanceAndPublishesEvent() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1000.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.charge(CREDIT_ID, new BigDecimal("500.00"))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.outStandingBalance().compareTo(new BigDecimal("1500.00")) == 0);

        verify(creditEventPublisher).publishCreditUpdated(any(Credit.class), eq(false));
    }

    @Test
    void charge_whenNewBalanceEqualsLimit_isAllowed() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1000.00"));
        givenSaveReturnsArgument();
        givenPublishSucceeds();

        creditService.charge(CREDIT_ID, new BigDecimal("2000.00"))
                .test()
                .assertNoErrors()
                .assertValue(response -> response.outStandingBalance().compareTo(new BigDecimal("3000.00")) == 0);
    }

    @Test
    void charge_whenNewBalanceExceedsLimit_returnsBusinessError() {
        givenExistingCredit(credit(CreditType.CREDIT_CARD, "3000.00", "1000.00"));

        creditService.charge(CREDIT_ID, new BigDecimal("2000.01"))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Credit limit exceed"));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void charge_whenCreditIsLoan_returnsBusinessError() {
        givenExistingCredit(credit(CreditType.LOAN, "5000.00", "4000.00"));

        creditService.charge(CREDIT_ID, new BigDecimal("100.00"))
                .test()
                .assertError(BusinessLogicException.class)
                .assertError(error -> error.getMessage().equals("Charges are only allowed on credit cards"));

        verify(creditRepository, never()).save(any(Credit.class));
        verifyNoInteractions(creditEventPublisher);
    }

    @Test
    void charge_whenCreditDoesNotExist_returnsNotFoundError() {
        givenNoCredit();

        creditService.charge(CREDIT_ID, new BigDecimal("100.00"))
                .test()
                .assertError(CreditNotFoundException.class);

        verifyNoInteractions(creditEventPublisher);
    }

    private void givenNoOverdueDebt() {
        when(overdueDebtChecker.hasOverdueDebt(CUSTOMER_ID)).thenReturn(Single.just(false));
    }

    private void givenCustomerOfType(CustomerType customerType) {
        when(customerClient.findById(CUSTOMER_ID))
                .thenReturn(Single.just(new CustomerResponse(CUSTOMER_ID, customerType)));
    }

    private void givenExistingCredit(Credit credit) {
        when(creditRepository.findById(CREDIT_ID)).thenReturn(Maybe.just(credit));
    }

    private void givenNoCredit() {
        when(creditRepository.findById(CREDIT_ID)).thenReturn(Maybe.empty());
    }

    private void givenSaveAssignsId() {
        when(creditRepository.save(any(Credit.class))).thenAnswer(invocation -> {
            Credit toSave = invocation.getArgument(0);
            toSave.setId(CREDIT_ID);
            return Single.just(toSave);
        });
    }

    private void givenSaveReturnsArgument() {
        when(creditRepository.save(any(Credit.class)))
                .thenAnswer(invocation -> Single.just(invocation.getArgument(0)));
    }

    private void givenPublishSucceeds() {
        when(creditEventPublisher.publishCreditUpdated(any(Credit.class), anyBoolean()))
                .thenReturn(Completable.complete());
    }

    private static CreditRequest request(CreditType creditType, String creditLimit, LocalDate dueDate) {
        return new CreditRequest(CUSTOMER_ID, creditType, new BigDecimal(creditLimit), dueDate);
    }

    private static Credit credit(CreditType creditType, String creditLimit, String outstandingBalance) {
        return Credit.builder()
                .id(CREDIT_ID)
                .customerId(CUSTOMER_ID)
                .creditType(creditType)
                .creditLimit(new BigDecimal(creditLimit))
                .outStandingBalance(new BigDecimal(outstandingBalance))
                .dueDate(DUE_DATE)
                .build();
    }
}
