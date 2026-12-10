package com.paynest.risk;
import com.paynest.domain.Transaction;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.*;
import static org.junit.jupiter.api.Assertions.*;
class BasicRiskEvaluatorTest {
    @Test void amountThresholdsProduceExplainableRisk(){
        BasicRiskEvaluator evaluator=new BasicRiskEvaluator(RiskConfig.defaults(),new InMemoryTransactionHistory());
        assertEquals(RiskLevel.LOW,evaluator.evaluate(tx("100.00","FNB",0)));
        assertEquals(RiskLevel.MEDIUM,evaluator.evaluate(tx("5000.00","FNB",0)));
        assertEquals(RiskLevel.HIGH,evaluator.evaluate(tx("20000.00","FNB",0)));
    }
    @Test void repeatedBankAttemptsIncreaseRisk(){
        InMemoryTransactionHistory history=new InMemoryTransactionHistory();
        BasicRiskEvaluator evaluator=new BasicRiskEvaluator(RiskConfig.defaults(),history);
        Instant now=Instant.parse("2026-11-27T10:00:00Z");
        history.record(new Transaction(new BigDecimal("10"),"ABSA",now.minusSeconds(30)));
        history.record(new Transaction(new BigDecimal("10"),"ABSA",now.minusSeconds(20)));
        assertEquals(RiskLevel.MEDIUM,evaluator.evaluate(new Transaction(new BigDecimal("10"),"ABSA",now)));
        history.record(new Transaction(new BigDecimal("10"),"ABSA",now.minusSeconds(10)));
        history.record(new Transaction(new BigDecimal("10"),"ABSA",now.minusSeconds(5)));
        assertEquals(RiskLevel.HIGH,evaluator.evaluate(new Transaction(new BigDecimal("10"),"ABSA",now)));
    }
    private Transaction tx(String amount,String bank,long offset){return new Transaction(new BigDecimal(amount),bank,Instant.parse("2026-11-27T10:00:00Z").plusSeconds(offset));}
}
