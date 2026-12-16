package com.example.app.customer;

/** Kind of contract: the first one, a change of scope or amount, or a renewal (SM 연간 재계약 등). */
public enum ContractKind {
    INITIAL("최초"),
    CHANGE("변경"),
    RENEWAL("갱신");

    private final String label;

    ContractKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
