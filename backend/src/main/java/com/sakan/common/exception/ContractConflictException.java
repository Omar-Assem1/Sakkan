package com.sakan.common.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** A contract cannot be created or modified because of a state or uniqueness conflict. Maps to HTTP 409. */
@ResponseStatus(HttpStatus.CONFLICT)
public class ContractConflictException extends RuntimeException {

    public ContractConflictException(String message) {
        super(message);
    }
}
