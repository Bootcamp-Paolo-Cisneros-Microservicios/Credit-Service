package com.bootcamp.credit_service.dto.response;

import com.bootcamp.credit_service.model.enums.CustomerType;

public record CustomerResponse(
        String id,
        CustomerType customerType
) {
}
