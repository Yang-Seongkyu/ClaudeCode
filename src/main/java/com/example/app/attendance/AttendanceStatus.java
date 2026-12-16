package com.example.app.attendance;

/** Result of one work day. See {@link AttendanceService#statusOf} for how it is decided. */
public enum AttendanceStatus {
    NORMAL("정상"),
    LATE("지각"),
    EARLY_LEAVE("조퇴"),
    LATE_EARLY_LEAVE("지각·조퇴"),
    HOLIDAY_WORK("휴일근무"),
    WORKING("근무 중"),
    MISSING_CHECK_OUT("퇴근 기록 없음"),
    ABSENT("결근"),
    VACATION("휴가");

    private final String label;

    AttendanceStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
