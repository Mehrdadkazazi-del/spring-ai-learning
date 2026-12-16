package com.fiat.spring_ai_learning.prompt;

public enum FinancialContext {
    NONE(null, null),
    WITHDRAWAL_POLICY("withdrawal-policy-v1", "withdrawal-policy.txt"),
    TRANSACTION_STATISTICS("transaction-statistics-v1", "transaction-statistics.txt");

    private final String fixtureId;
    private final String resourceName;

    FinancialContext(String fixtureId, String resourceName) {
        this.fixtureId = fixtureId;
        this.resourceName = resourceName;
    }

    public String fixtureId() {
        return fixtureId;
    }

    String resourceName() {
        return resourceName;
    }
}
