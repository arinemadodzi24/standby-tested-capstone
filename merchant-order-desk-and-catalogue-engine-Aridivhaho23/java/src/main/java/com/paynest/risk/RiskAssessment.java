package com.paynest.risk;
import java.util.List;
public record RiskAssessment(RiskLevel level, List<String> reasons) {
    public RiskAssessment { reasons=List.copyOf(reasons); }
}
