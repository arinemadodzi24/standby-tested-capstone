package com.paynest.app;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;

import com.paynest.checkout.CheckoutService;
import com.paynest.config.RoutingConfig;
import com.paynest.domain.Customer;
import com.paynest.domain.Order;
import com.paynest.domain.Product;
import com.paynest.payment.PaymentMethod;
import com.paynest.payment.PaymentProcessor;
import com.paynest.payment.RoutedPaymentProcessing;
import com.paynest.reliability.ReliableTransactionPipeline;
import com.paynest.payment.rails.BitcoinPayment;
import com.paynest.payment.rails.BuyNowPayLaterPayment;
import com.paynest.payment.rails.CardDetails;
import com.paynest.payment.rails.CardPayment;
import com.paynest.payment.rails.EftMode;
import com.paynest.payment.rails.EftPayment;
import com.paynest.payment.rails.SplitPayment;
import com.paynest.payment.rails.VoucherPayment;
import com.paynest.payment.rails.WalletPayment;
import com.paynest.persistence.Database;
import com.paynest.persistence.JdbcPaymentAttemptStore;
import com.paynest.persistence.JdbcTransactionHistory;
import com.paynest.persistence.PaymentAttemptReportingService;
import com.paynest.providers.ProviderA;
import com.paynest.providers.ProviderB;
import com.paynest.risk.BasicRiskEvaluator;
import com.paynest.routing.DecisionLogger;
import com.paynest.routing.DefaultRoutingEngine;
import com.paynest.rules.AmountRoutingRule;
import com.paynest.rules.BankSupportRule;
import com.paynest.rules.FallbackRule;
import com.paynest.rules.RoutingRule;
import com.paynest.service.OrderService;
import com.paynest.service.OrderSummaryPrinter;

/** Application entry point and executable demonstration of every supported payment method. */
public final class PayNestApplication {
    private PayNestApplication() { }

    public static void main(String[] args) {
        CheckoutService checkoutService = new CheckoutService(new PaymentProcessor());
        Order order = buildOrder(1);
        // The summary and the first successful payment deliberately refer to this same Order.
        System.out.println(new OrderSummaryPrinter().printSummary(order));
        demonstrateAllPaymentMethods(checkoutService, order);
        demonstrateCardValidation();
        demonstrateCapstone4Routing();
    }

    private static Order buildOrder(int orderId) {

        Product laptop = new Product(orderId * 10 + 1, "Laptop", new BigDecimal("12000.00"), 5);
        Product mouse = new Product(orderId * 10 + 2, "Wireless Mouse", new BigDecimal("350.00"), 20);
        Product keyboard = new Product(orderId * 10 + 3, "Mechanical Keyboard", new BigDecimal("1500.00"), 10);

        Customer customer = new Customer(orderId, "Ari Nemadodzi", "ari@example.com");

        OrderService service = new OrderService();
        Order order = service.createOrder(orderId, customer);

        service.addToOrder(order, laptop, 1);
        service.addToOrder(order, mouse, 3);
        service.addToOrder(order, keyboard, 2);
        return order;
    }

    /**
     * Demonstrates every rail. The first rail pays the supplied order (the one printed by main);
     * remaining rails use fresh orders so each example is an independent checkout.
     */
    public static void demonstrateAllPaymentMethods(CheckoutService checkoutService, Order firstOrder) {
        List<PaymentMethod> methods = List.of(
                new CardPayment(new CardDetails("4111 1111 1111 1111", YearMonth.now().plusYears(2), "123")),
                new EftPayment(),
                new EftPayment(EftMode.INSTANT),
                new WalletPayment(100_000.00),
                new VoucherPayment("DEMO-VOUCHER-1234", 100_000.00),
                new BitcoinPayment("bc1qdemodestinationaddress", () -> new BigDecimal("1000000.00")),
                new BuyNowPayLaterPayment(100_000.00),
                new SplitPayment(List.of(
                        new SplitPayment.Allocation(new WalletPayment(10_000.00), 5_000.00),
                        new SplitPayment.Allocation(new VoucherPayment("SPLIT-DEMO-1234", 100_000.00), 13_457.50)))
        );
        int id = 2;
        boolean first = true;
        for (PaymentMethod method : methods) {
            System.out.println("\n--- Testing " + method.getPaymentType() + " ---");
            Order orderToPay = first ? firstOrder : buildOrder(id++);
            checkoutService.checkout(orderToPay, method);
            first = false;
        }
    }

    /** Capstone 4: SMART ROUTING */
    private static void demonstrateCapstone4Routing() {
        System.out.println("\n========== CAPSTONE 4: SMART ROUTING ==========");
        RoutingConfig config = RoutingConfig.demoDefaults();
        ProviderA providerA = new ProviderA();
        ProviderB providerB = new ProviderB();
        List<RoutingRule> rules = List.of(
                new BankSupportRule(10, "ProviderA", config),
                new BankSupportRule(10, "ProviderB", config),
                new AmountRoutingRule(20, "ProviderA", config),
                new AmountRoutingRule(20, "ProviderB", config),
                new FallbackRule(100, config));
        String dataDirectory = System.getenv().getOrDefault("PAYNEST_DB_DIR", "data");
        Database database = Database.file(Path.of(dataDirectory));
        database.initializeSchemaFromClasspath();
        JdbcPaymentAttemptStore attemptStore = new JdbcPaymentAttemptStore(database);
        JdbcTransactionHistory history = new JdbcTransactionHistory(database);
        BasicRiskEvaluator risk = new BasicRiskEvaluator(com.paynest.risk.RiskConfig.defaults(), history);
        DefaultRoutingEngine router = new DefaultRoutingEngine(rules, List.of(providerA, providerB), config);
        RoutedPaymentProcessing routed = new RoutedPaymentProcessing(
                router, risk, history, new PaymentProcessor(), new DecisionLogger(), attemptStore);
        // Capstone 5 exposes the lifecycle through a named reliability pipeline boundary.
        ReliableTransactionPipeline pipeline = new ReliableTransactionPipeline(routed);
        CheckoutService routedCheckout = new CheckoutService(pipeline);

        Order routedOrder = new Order(100, new Customer(100, "Routing Demo", "routing@example.com"));
        Product demoProduct = new Product(100, "Routing Demo Item", new BigDecimal("100.00"), 2);
        routedOrder.addItem(demoProduct, 1);
        // R115.00 including VAT is a low-value ABSA transaction and should use Provider A.
        routedCheckout.checkout(routedOrder, new EftPayment(), "ABSA", "demo-order-100-attempt-1");

        // Keep the unsupported-bank trace executable and aligned with the README example.
        Order unsupportedBankOrder = new Order(101, new Customer(101, "Unsupported Bank Demo",
                "unsupported-bank@example.com"));
        unsupportedBankOrder.addItem(new Product(101, "Unsupported Bank Demo Item",
                new BigDecimal("100.00"), 2), 1);
        routedCheckout.checkout(unsupportedBankOrder, new EftPayment(),
                "CAPITEC", "demo-order-101-unsupported-bank");

        System.out.println(new PaymentAttemptReportingService(attemptStore).render());
    }

    private static void demonstrateCardValidation()
    {
        try {
            new CardDetails("4111 1111 1111 1111", YearMonth.now().plusYears(2), "1234");
        } catch (IllegalArgumentException ex) {
            System.out.println("Card rejected as expected: " + ex.getMessage());
        }
    }
}