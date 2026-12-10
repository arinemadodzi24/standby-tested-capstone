package com.paynest.persistence;

/** Same idempotency key submitted with a different business request. */
public final class IdempotencyConflictException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    public IdempotencyConflictException(String key) {
        super("Idempotency key '" + key + "' was already used for a different order or amount");
    }
}
