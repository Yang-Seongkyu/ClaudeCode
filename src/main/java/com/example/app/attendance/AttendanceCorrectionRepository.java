package com.example.app.attendance;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceCorrectionRepository extends JpaRepository<AttendanceCorrection, Long> {

    boolean existsByAttendanceIdAndStatus(Long attendanceId, CorrectionStatus status);

    boolean existsByApproverId(Long approverId);

    List<AttendanceCorrection> findByAttendanceIdIn(List<Long> attendanceIds);
}
