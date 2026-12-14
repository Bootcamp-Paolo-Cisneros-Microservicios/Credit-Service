package com.bootcamp.credit_service.service.impl;

import com.bootcamp.credit_service.client.customer.ResilientCustomerClient;
import com.bootcamp.credit_service.config.CreditProperties;
import com.bootcamp.credit_service.dto.request.CreditRequest;
import com.bootcamp.credit_service.dto.response.CreditBalanceResponse;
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
import com.bootcamp.credit_service.service.interfaces.CreditService;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.math.BigDecimal;
import java.time.LocalDate;

@Slf4j
@AllArgsConstructor
@Service
public class CreditServiceImpl implements CreditService {

    private final CreditRepository creditRepository;
    private final CreditMapper creditMapper;
    private final ResilientCustomerClient customerClientAdapter;
    private final OverdueDebtChecker overdueDebtChecker;
    private final CreditEventPublisher creditEventPublisher;
    private final CreditProperties creditProperties;

    @Override
    public Single<CreditResponse> create(CreditRequest creditRequest) {
        log.info("Credit {} for customer {}", creditRequest.creditType(), creditRequest.customerId());
        if (creditRequest.dueDate() != null && creditRequest.dueDate().isBefore(LocalDate.now())) {
            return Single.error(new BusinessLogicException("Due date cannot be in the past"));
        }
        return validateNoOverdueDebt(creditRequest.customerId())
                .andThen(Single.defer(() -> findCustomer(creditRequest.customerId())))
                .flatMapCompletable(customer -> validateRules(customer.customerType(), creditRequest))
                .andThen(Single.defer(() -> creditRepository.save(buildCredit(creditRequest))))
                .flatMap(saved -> publishCreditUpdated(saved, false))
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Flowable<CreditResponse> findAll() {
        log.debug("Finding all credits");
        return creditRepository.findAll()
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Single<CreditResponse> findById(String id) {
        log.debug("Finding credit {}" , id);
        return findCredit(id)
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Flowable<CreditResponse> findByCustomerId(String customerId) {
        log.debug("Finding credits of customer {}" , customerId);
        return creditRepository.findByCustomerId(customerId)
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Single<CreditResponse> update(CreditRequest creditRequest, String id) {
        log.info("Updating credit {}", id);
        return findCredit(id)
                .flatMap(credit -> {
                    if (creditRequest.creditLimit().compareTo(credit.getOutStandingBalance()) < 0) {
                       return Single.error(new BusinessLogicException(
                               "Credit limit cannot be lower than the outstanding balance"
                       ));
                    }
                    creditMapper.updateCredit(credit, creditRequest);
                    return creditRepository.save(credit);
                })
                .flatMap(saved -> publishCreditUpdated(saved, false))
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Completable delete(String id) {
        log.info("Deleting credit {}", id);
        return findCredit(id)
                .flatMap(credit -> creditRepository.delete(credit)
                        .andThen(publishCreditUpdated(credit, true)))
                .ignoreElement();
    }

    @Override
    public Single<CreditBalanceResponse> getBalance(String id) {
        log.debug("Getting balance of credit {}", id);
        return findCredit(id)
                .map(creditMapper::toCreditBalanceResponse);
    }

    @Override
    public Single<CreditResponse> pay(String id, BigDecimal amount) {
        log.info("Paying {} to credit {}", amount, id);
        return findCredit(id)
                .flatMap(credit -> {
                    if (amount.compareTo(credit.getOutStandingBalance()) > 0) {
                        return Single.error(new BusinessLogicException("Payment exceeds the outstanding balance"));
                    }
                    credit.setOutStandingBalance(credit.getOutStandingBalance().subtract(amount));
                    return creditRepository.save(credit);
                })
                .flatMap(saved -> publishCreditUpdated(saved, false))
                .map(creditMapper::toCreditResponse);
    }

    @Override
    public Single<CreditResponse> charge(String id, BigDecimal amount) {
        log.info("Charging {} to credit card {}" , amount, id);
        return findCredit(id)
                .flatMap(credit -> {
                    if (credit.getCreditType() != CreditType.CREDIT_CARD) {
                        return Single.error(new BusinessLogicException("Charges are only allowed on credit cards"));
                    }
                    BigDecimal newBalance = credit.getOutStandingBalance().add(amount);
                    if (newBalance.compareTo(credit.getCreditLimit()) > 0) {
                        return Single.error(new BusinessLogicException("Credit limit exceed"));
                    }
                    credit.setOutStandingBalance(newBalance);
                    return creditRepository.save(credit);
                })
                .flatMap(saved -> publishCreditUpdated(saved, false))
                .map(creditMapper::toCreditResponse);
    }

    private Completable validateNoOverdueDebt(String customerId) {
        return overdueDebtChecker.hasOverdueDebt(customerId)
                .flatMapCompletable(hasOverdueDebt -> hasOverdueDebt
                        ? Completable.error(new BusinessLogicException("Customer has overdue debt"))
                        : Completable.complete());
    }

    private Single<Credit> publishCreditUpdated(Credit credit, boolean deleted) {
        return creditEventPublisher.publishCreditUpdated(credit, deleted)
                .andThen(Single.just(credit));
    }

    private Single<Credit> findCredit(String id) {
        return  creditRepository.findById(id)
                .switchIfEmpty(Single.error(new CreditNotFoundException(id)));
    }

    private Single<CustomerResponse> findCustomer(String customerId) {
        return customerClientAdapter.findById(customerId)
                .onErrorResumeNext(
                        error -> error  instanceof WebClientResponseException.NotFound
                        ? Single.error(new BusinessLogicException("Customer not found: " + customerId))
                        : Single.error(error)
                );
    }

    private Completable validateRules(CustomerType customerType, CreditRequest creditRequest) {
        if (customerType.isPersonal() && creditRequest.creditType() == CreditType.LOAN) {
            return creditRepository.existsByCustomerIdAndCreditType(creditRequest.customerId(), CreditType.LOAN)
                    .flatMapCompletable(exists ->
                            exists ? Completable.error(
                                            new BusinessLogicException("Personal customers can only have one loan"))
                                   : Completable.complete()
                    );
        }
        return Completable.complete();
    }

    private Credit buildCredit(CreditRequest creditRequest) {
        Credit credit = creditMapper.toCredit(creditRequest);
        credit.setOutStandingBalance(
                creditRequest.creditType() == CreditType.LOAN ? creditRequest.creditLimit() : BigDecimal.ZERO
        );
        if (credit.getDueDate() == null) {
            credit.setDueDate(LocalDate.now().plusDays(creditProperties.paymentTermDays()));
        }
        return credit;
    }
}
