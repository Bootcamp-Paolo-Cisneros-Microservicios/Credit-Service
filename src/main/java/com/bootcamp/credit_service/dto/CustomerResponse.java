package com.bootcamp.credit_service.dto;

import com.bootcamp.credit_service.model.CustomerType;

public record CustomerResponse(
        String id,
        CustomerType customerType
) {
}
