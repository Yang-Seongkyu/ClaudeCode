package com.example.app.attendance;

/** State of a correction request (정정 요청). */
public enum CorrectionStatus {
    REQUESTED("신청"),
    APPROVED("승인"),
    REJECTED("반려");

    private final String label;

    CorrectionStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
