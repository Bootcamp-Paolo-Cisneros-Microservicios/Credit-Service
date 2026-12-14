package com.bootcamp.credit_service.repository;

import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.model.enums.CreditType;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import org.springframework.data.repository.reactive.RxJava3CrudRepository;

public interface CreditRepository extends RxJava3CrudRepository<Credit, String> {
    Flowable<Credit> findByCustomerId(String id);

    Single<Boolean> existsByCustomerIdAndCreditType(String  customerId, CreditType creditType);
}
