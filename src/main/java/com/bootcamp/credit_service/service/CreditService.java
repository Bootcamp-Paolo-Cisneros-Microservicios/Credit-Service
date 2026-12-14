package com.bootcamp.credit_service.service;

import com.bootcamp.credit_service.dto.CreditBalanceResponse;
import com.bootcamp.credit_service.dto.CreditRequest;
import com.bootcamp.credit_service.dto.CreditResponse;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;

import java.math.BigDecimal;

public interface CreditService {

    Single<CreditResponse> create(CreditRequest creditRequest);

    Flowable<CreditResponse> findAll();

    Single<CreditResponse> findById(String id);

    Flowable<CreditResponse> findByCustomerId(String customerId);

    Single<CreditResponse> update(CreditRequest creditRequest, String id);

    Completable delete(String id);

    Single<CreditBalanceResponse> getBalance(String id);

    Single<CreditResponse> pay(String id, BigDecimal amount);

    Single<CreditResponse> charge(String id, BigDecimal amount);
}
