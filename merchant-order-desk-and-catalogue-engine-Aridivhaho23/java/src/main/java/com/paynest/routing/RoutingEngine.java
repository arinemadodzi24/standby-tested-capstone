package com.paynest.routing;
import com.paynest.domain.Transaction;
public interface RoutingEngine { RouteDecision route(Transaction transaction); }
