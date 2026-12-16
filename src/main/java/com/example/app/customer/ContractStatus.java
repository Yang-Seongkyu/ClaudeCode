package com.example.app.customer;

/**
 * Where a contract stands. A SIGNED contract must have an amount; a TERMINATED one must have its
 * terminated date. Only NEGOTIATING contracts can be deleted: a signed one is terminated instead.
 */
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
