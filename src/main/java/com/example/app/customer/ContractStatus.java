package com.example.app.customer;

/** Where a contract stands. A SIGNED contract must have an amount. */
public enum ContractStatus {
    NEGOTIATING("협의 중"),
    SIGNED("체결"),
    TERMINATED("해지");

    private final String label;

    ContractStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
