package com.bootcamp.credit_service.service.interfaces;

import com.bootcamp.credit_service.dto.response.CreditBalanceResponse;
import com.bootcamp.credit_service.dto.request.CreditRequest;
import com.bootcamp.credit_service.dto.response.CreditResponse;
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
