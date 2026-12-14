package com.bootcamp.credit_service.mapper;

import com.bootcamp.credit_service.dto.response.CreditBalanceResponse;
import com.bootcamp.credit_service.dto.request.CreditRequest;
import com.bootcamp.credit_service.dto.response.CreditResponse;
import com.bootcamp.credit_service.model.document.Credit;
import com.bootcamp.credit_service.model.enums.CreditType;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

import java.math.BigDecimal;

@Mapper(componentModel = "spring")
public interface CreditMapper {

    Credit toCredit(CreditRequest creditRequest);

    CreditResponse toCreditResponse(Credit credit);

    @Mapping(target = "creditId", source = "id")
    @Mapping(target = "availableCredit",  expression = "java(calculateAvailableCredit(credit))")
    CreditBalanceResponse toCreditBalanceResponse(Credit credit);

    @Mapping(target = "customerId", ignore = true)
    @Mapping(target = "creditType", ignore = true)
    @Mapping(target = "dueDate", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void updateCredit(@MappingTarget Credit credit, CreditRequest creditRequest);

    default BigDecimal calculateAvailableCredit(Credit credit) {
        return credit.getCreditType() == CreditType.CREDIT_CARD
                ? credit.getCreditLimit().subtract(credit.getOutStandingBalance())
                : null;
    }
}
