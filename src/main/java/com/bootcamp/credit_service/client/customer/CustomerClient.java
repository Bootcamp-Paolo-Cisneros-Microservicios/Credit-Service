package com.bootcamp.credit_service.client.customer;

import com.bootcamp.credit_service.dto.response.CustomerResponse;
import io.reactivex.rxjava3.core.Single;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange("/customers")
public interface CustomerClient {

    @GetExchange("/{id}")
    Single<CustomerResponse> findById(@PathVariable String id);
}
