package com.example.app.attendance;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {

    Optional<AttendanceRecord> findByUserIdAndWorkDate(Long userId, LocalDate workDate);

    List<AttendanceRecord> findByWorkDateBetween(LocalDate from, LocalDate to);

    List<AttendanceRecord> findByUserIdAndWorkDateBetween(Long userId, LocalDate from, LocalDate to);

    boolean existsByUserId(Long userId);
}
