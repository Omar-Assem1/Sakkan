package com.sakan.common.exception;

/** The buyer already has an active offer for this listing. */
public class ActiveOfferConflictException extends RuntimeException {

    public ActiveOfferConflictException(String message) {
        super(message);
    }
}
