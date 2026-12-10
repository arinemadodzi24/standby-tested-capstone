package com.paynest.risk;
import com.paynest.domain.Transaction;
public interface RiskEvaluator {
    RiskLevel evaluate(Transaction transaction);
    RiskAssessment assess(Transaction transaction);
}
