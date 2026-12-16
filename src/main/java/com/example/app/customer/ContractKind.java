package com.example.app.customer;

/**
 * Kind of contract: the first one, a change of scope or amount (points to the contract it changes), or
 * 하자보수 (warranty), which may be added even after the project is completed. A new SM term (재계약) is
 * not a contract kind: it becomes a new project (user decision, 2026-12-16).
 */
public enum ContractKind {
    INITIAL("최초"),
    CHANGE("변경"),
    WARRANTY("하자보수");

    private final String label;

    ContractKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
