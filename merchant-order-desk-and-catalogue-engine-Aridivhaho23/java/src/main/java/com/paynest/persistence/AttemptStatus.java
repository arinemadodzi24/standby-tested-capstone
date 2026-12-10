package com.paynest.persistence;

/** Persisted lifecycle. Terminal states cannot transition to another state. */
public enum AttemptStatus {
    RECEIVED, RISK_REVIEW, ROUTING, PROCESSING, SUCCEEDED, FAILED, HELD;

    public boolean canTransitionTo(AttemptStatus next) {
        return switch (this) {
            case RECEIVED -> next == RISK_REVIEW || next == FAILED;
            case RISK_REVIEW -> next == ROUTING || next == HELD || next == FAILED;
            case ROUTING -> next == PROCESSING || next == FAILED;
            case PROCESSING -> next == SUCCEEDED || next == FAILED;
            case SUCCEEDED, FAILED, HELD -> false;
        };
    }

    public boolean isTerminal() {
        return this == SUCCEEDED || this == FAILED || this == HELD;
    }
}
