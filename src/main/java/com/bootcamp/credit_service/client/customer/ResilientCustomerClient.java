package com.bootcamp.credit_service.client.customer;

import com.bootcamp.credit_service.dto.response.CustomerResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.timelimiter.annotation.TimeLimiter;
import io.reactivex.rxjava3.core.Single;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class ResilientCustomerClient {

    private final CustomerClient customerClient;

    @CircuitBreaker(name = "customer-service")
    @TimeLimiter(name = "customer-service")
    public Single<CustomerResponse> findById(String id) {
        return customerClient.findById(id);
    }
}
