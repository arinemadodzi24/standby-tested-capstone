package com.paynest.risk;
import com.paynest.domain.Transaction;
import java.time.Instant;
import java.util.*;
/** Explainable amount-tier and per-bank velocity risk assessment. */
public final class BasicRiskEvaluator implements RiskEvaluator {
    private final RiskConfig config; private final TransactionHistory history;
    public BasicRiskEvaluator(){this(RiskConfig.defaults(),new InMemoryTransactionHistory());}
    public BasicRiskEvaluator(RiskConfig config,TransactionHistory history){this.config=Objects.requireNonNull(config);this.history=Objects.requireNonNull(history);}
    @Override public RiskLevel evaluate(Transaction tx){return assess(tx).level();}
    @Override public RiskAssessment assess(Transaction tx){
        Objects.requireNonNull(tx); long recent=history.countForBankBetween(tx.getBank(),tx.getTimestamp().minus(config.velocityWindow()),tx.getTimestamp());
        List<String> reasons=new ArrayList<>();
        boolean highAmount=tx.getAmount().compareTo(config.highAmount())>=0;
        boolean highVelocity=recent+1>=config.highAttempts();
        boolean mediumAmount=tx.getAmount().compareTo(config.mediumAmount())>=0;
        boolean mediumVelocity=recent+1>=config.mediumAttempts();
        if(highAmount) reasons.add("amount >= high-risk threshold " + config.highAmount());
        if(highVelocity) reasons.add("bank attempt frequency >= " + config.highAttempts() + " within " + config.velocityWindow());
        if(highAmount||highVelocity) return new RiskAssessment(RiskLevel.HIGH,reasons);
        if(mediumAmount) reasons.add("amount >= medium-risk threshold " + config.mediumAmount());
        if(mediumVelocity) reasons.add("bank attempt frequency >= " + config.mediumAttempts() + " within " + config.velocityWindow());
        if(mediumAmount||mediumVelocity) return new RiskAssessment(RiskLevel.MEDIUM,reasons);
        reasons.add("amount and recent bank-attempt frequency are below configured thresholds");
        return new RiskAssessment(RiskLevel.LOW,reasons);
    }
    public TransactionHistory history(){return history;}
}
