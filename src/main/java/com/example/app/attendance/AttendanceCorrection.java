package com.example.app.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** One row of "attendance_corrections": a request to change the recorded check-in or check-out time. */
@Entity
@Table(name = "attendance_corrections")
public class AttendanceCorrection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attendance_id", nullable = false)
    private Long attendanceId;

    @Column(name = "requester_id", nullable = false)
    private Long requesterId;

    /** Null keeps the recorded time. */
    @Column(name = "new_check_in")
    private LocalTime newCheckIn;

    @Column(name = "new_check_out")
    private LocalTime newCheckOut;

    @Column(nullable = false, length = 200)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CorrectionStatus status;

    @Column(name = "approver_id")
    private Long approverId;

    @Column(name = "reject_reason", length = 200)
    private String rejectReason;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AttendanceCorrection() {
        // Required by JPA
    }

    public AttendanceCorrection(Long attendanceId, Long requesterId, LocalTime newCheckIn, LocalTime newCheckOut,
            String reason, LocalDateTime createdAt) {
        this.attendanceId = attendanceId;
        this.requesterId = requesterId;
        this.newCheckIn = newCheckIn;
        this.newCheckOut = newCheckOut;
        this.reason = reason;
        this.status = CorrectionStatus.REQUESTED;
        this.createdAt = createdAt;
    }

    /** Records the decision. Used by AttendanceService, and by the demo seeder to back-date one. */
    public void decide(CorrectionStatus status, Long approverId, String rejectReason, LocalDateTime when) {
        this.status = status;
        this.approverId = approverId;
        this.rejectReason = rejectReason;
        this.decidedAt = when;
    }

    public Long getId() { return id; }
    public Long getAttendanceId() { return attendanceId; }
    public Long getRequesterId() { return requesterId; }
    public LocalTime getNewCheckIn() { return newCheckIn; }
    public LocalTime getNewCheckOut() { return newCheckOut; }
    public String getReason() { return reason; }
    public CorrectionStatus getStatus() { return status; }
    public Long getApproverId() { return approverId; }
    public String getRejectReason() { return rejectReason; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
