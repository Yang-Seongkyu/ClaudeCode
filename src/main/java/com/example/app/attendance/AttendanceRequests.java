package com.example.app.attendance;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/** Request bodies of the attendance API. */
public final class AttendanceRequests {

    private AttendanceRequests() {
    }

    /** Check-in or check-out button for this user, at the server's current time. */
    public record Punch(
            @NotNull(message = "직원을 골라 주세요.") Long userId) {
    }

    /** Ask to change a recorded time. Null keeps that time. */
    public record Correction(
            @NotNull(message = "직원을 골라 주세요.") Long userId,
            @NotNull(message = "날짜를 입력해 주세요.") LocalDate workDate,
            LocalTime newCheckIn,
            LocalTime newCheckOut,
            @NotBlank(message = "사유를 입력해 주세요.")
            @Size(max = 200, message = "사유는 200자 이하로 입력해 주세요.") String reason) {
    }

    /** Approve or reject a correction. reason is used when rejecting. */
    public record Decision(
            @NotNull(message = "처리하는 사람을 골라 주세요.") Long approverId,
            @Size(max = 200, message = "사유는 200자 이하로 입력해 주세요.") String reason) {
    }

    /** Mark or unmark a day as 휴가. actorId must be an admin (anyone while no admin exists). */
    public record Vacation(
            @NotNull(message = "처리하는 사람을 골라 주세요.") Long actorId,
            @NotNull(message = "직원을 골라 주세요.") Long userId,
            @NotNull(message = "날짜를 입력해 주세요.") LocalDate workDate,
            @NotNull(message = "휴가 여부를 정해 주세요.") Boolean vacation) {
    }

    public record NewHoliday(
            @NotNull(message = "날짜를 입력해 주세요.") LocalDate date,
            @NotBlank(message = "공휴일 이름을 입력해 주세요.")
            @Size(max = 50, message = "공휴일 이름은 50자 이하로 입력해 주세요.") String name) {
    }
}
