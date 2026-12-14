package com.bootcamp.credit_service.controller;

import com.bootcamp.credit_service.dto.request.AmountRequest;
import com.bootcamp.credit_service.dto.response.CreditBalanceResponse;
import com.bootcamp.credit_service.dto.request.CreditRequest;
import com.bootcamp.credit_service.dto.response.CreditResponse;
import com.bootcamp.credit_service.service.interfaces.CreditService;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.core.Flowable;
import io.reactivex.rxjava3.core.Single;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/credits")
@RequiredArgsConstructor
public class CreditController {

    private final CreditService creditService;


    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Single<CreditResponse> create(@Valid @RequestBody CreditRequest creditRequest) {
        return creditService.create(creditRequest);
    }

    @GetMapping
    public Flowable<CreditResponse> findAll() {
        return creditService.findAll();
    }

    @GetMapping("/{id}")
    public Single<CreditResponse> findById(@PathVariable String id) {
        return creditService.findById(id);
    }

    @GetMapping("/customer/{customerId}")
    public Flowable<CreditResponse> findByCustomerId(@PathVariable String customerId) {
        return creditService.findByCustomerId(customerId);
    }

    @PutMapping("/{id}")
    public Single<CreditResponse> update(@PathVariable String id, @Valid @RequestBody CreditRequest creditRequest) {
        return creditService.update(creditRequest, id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Completable delete(@PathVariable String id) {
        return creditService.delete(id);
    }

    @GetMapping("/{id}/balance")
    public Single <CreditBalanceResponse> getBalance(@PathVariable String id) {
        return creditService.getBalance(id);
    }

    @PatchMapping("/{id}/payment")
    public Single<CreditResponse> pay(@Valid @RequestBody AmountRequest amountRequest, @PathVariable String id) {
        return creditService.pay(id, amountRequest.amount());
    }

    @PatchMapping("/{id}/charge")
    public Single<CreditResponse> charge(@Valid @RequestBody AmountRequest amountRequest, @PathVariable String id) {
        return creditService.charge(id, amountRequest.amount());
    }
}
