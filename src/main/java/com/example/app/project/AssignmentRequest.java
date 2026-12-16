package com.example.app.project;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/**
 * Request body for putting a user on a project. role defaults to MEMBER, onSite to false, and a missing
 * endDate to the project's end date.
 */
public record AssignmentRequest(
        @NotNull(message = "배정할 직원을 골라 주세요.")
        Long userId,

        AssignmentRole role,

        Boolean onSite,

        @NotNull(message = "투입률을 입력해 주세요.")
        @Min(value = 1, message = "투입률은 1~100% 사이로 입력해 주세요.")
        @Max(value = 100, message = "투입률은 1~100% 사이로 입력해 주세요.")
        Integer allocation,

        @NotNull(message = "배정 시작일을 입력해 주세요.")
        LocalDate startDate,

        LocalDate endDate) {
}
