package com.example.app.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** Response bodies of the attendance API. */
public final class AttendanceViews {

    private AttendanceViews() {
    }

    /**
     * One calendar day of one user. status is null for a day with nothing to judge yet
     * (a future day, today before check-in, or a weekend/holiday without a record).
     */
    public record Day(
            LocalDate date,
            boolean workday,
            String holidayName,
            Long recordId,
            LocalTime checkIn,
            LocalTime checkOut,
            AttendanceStatus status,
            String statusLabel,
            Correction pendingCorrection) {
    }

    public record Correction(
            Long id,
            Long requesterId,
            String requesterName,
            Long departmentId,
            LocalDate workDate,
            LocalTime oldCheckIn,
            LocalTime oldCheckOut,
            LocalTime newCheckIn,
            LocalTime newCheckOut,
            String reason,
            CorrectionStatus status,
            String statusLabel,
            Long approverId,
            /** True when the only admin decided their own request. */
            boolean selfDecided,
            String rejectReason,
            LocalDateTime decidedAt,
            LocalDateTime createdAt) {
    }

    /** Month board: users × days. */
    public record Board(String month, List<DayHeader> days, List<BoardRow> rows) {
    }

    public record DayHeader(LocalDate date, boolean workday, String holidayName) {
    }

    public record BoardRow(Long userId, String name, Long departmentId, List<Cell> cells) {
    }

    public record Cell(AttendanceStatus status, String statusLabel, LocalTime checkIn, LocalTime checkOut) {
    }
}
