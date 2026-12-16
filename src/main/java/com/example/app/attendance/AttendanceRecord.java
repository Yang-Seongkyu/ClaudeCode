package com.example.app.attendance;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** One row of "attendance_records": a user's day. Created by Flyway migration V5. */
@Entity
@Table(name = "attendance_records")
public class AttendanceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "work_date", nullable = false)
    private LocalDate workDate;

    @Column(name = "check_in")
    private LocalTime checkIn;

    @Column(name = "check_out")
    private LocalTime checkOut;

    /** Status as of the last change; the API recomputes it on read (a day can turn into 퇴근 기록 없음). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AttendanceStatus status;

    /** Marked 휴가 by an admin until the leave feature exists. */
    @Column(nullable = false)
    private boolean vacation;

    @Column(name = "work_type", nullable = false, length = 20)
    private String workType = "OFFICE";

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AttendanceRecord() {
        // Required by JPA
    }

    public AttendanceRecord(Long userId, LocalDate workDate) {
        this.userId = userId;
        this.workDate = workDate;
        this.status = AttendanceStatus.ABSENT;
        this.createdAt = LocalDateTime.now(WorkClock.ZONE);
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public LocalDate getWorkDate() { return workDate; }
    public LocalTime getCheckIn() { return checkIn; }
    public LocalTime getCheckOut() { return checkOut; }
    public AttendanceStatus getStatus() { return status; }
    public boolean isVacation() { return vacation; }
    public String getWorkType() { return workType; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setCheckIn(LocalTime checkIn) { this.checkIn = checkIn; }
    public void setCheckOut(LocalTime checkOut) { this.checkOut = checkOut; }
    public void setStatus(AttendanceStatus status) { this.status = status; }
    public void setVacation(boolean vacation) { this.vacation = vacation; }
}
