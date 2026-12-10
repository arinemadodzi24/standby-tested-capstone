package com.paynest.routing;
import com.paynest.risk.RiskAssessment;
/** One structured, human-readable console record per payment attempt. */
public final class DecisionLogger {
    public void log(RouteDecision decision){
        System.out.println("[ROUTING] provider="+(decision.getSelectedProvider()==null?"NONE":decision.getSelectedProvider().getName())
                +" fallback="+decision.isFallbackUsed()+" rules="+decision.getAppliedRules()+" reason=\""+decision.getReason()+"\"");
    }
    public void logRisk(RiskAssessment risk){System.out.println("[RISK] level="+risk.level()+" reasons="+risk.reasons());}
    public void logReplay(com.paynest.persistence.PaymentAttempt attempt) {
        System.out.println("[IDEMPOTENCY_REPLAY] key=" + attempt.idempotencyKey()
                + " status=" + attempt.status() + " originalAttemptReused=true");
    }
}
