package com.paynest.risk;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;
/** Explicit risk policy; thresholds are configurable and documented in the README. */
public record RiskConfig(BigDecimal mediumAmount, BigDecimal highAmount, Duration velocityWindow,
                         int mediumAttempts, int highAttempts) {
    public RiskConfig {
        Objects.requireNonNull(mediumAmount); Objects.requireNonNull(highAmount); Objects.requireNonNull(velocityWindow);
        if(mediumAmount.signum()<=0 || highAmount.compareTo(mediumAmount)<0 || velocityWindow.isNegative() || velocityWindow.isZero()
                || mediumAttempts<1 || highAttempts<mediumAttempts) throw new IllegalArgumentException("Invalid risk configuration");
    }
    public static RiskConfig defaults(){return new RiskConfig(new BigDecimal("5000.00"),new BigDecimal("20000.00"),Duration.ofMinutes(10),3,5);}
}
