package com.bootcamp.credit_service.exception.custom;

public class CreditNotFoundException extends RuntimeException {
    public CreditNotFoundException(String id) {
        super("Credit not found with id: " + id);
    }
}
