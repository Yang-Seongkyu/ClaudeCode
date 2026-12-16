package com.example.app.project;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;

/** Request body for changing an assignment. Fields left out stay unchanged; clearEndDate true sets it to the project's end date. */
public record AssignmentUpdateRequest(
        AssignmentRole role,

        Boolean onSite,

        @Min(value = 1, message = "투입률은 1~100% 사이로 입력해 주세요.")
        @Max(value = 100, message = "투입률은 1~100% 사이로 입력해 주세요.")
        Integer allocation,

        LocalDate startDate,

        LocalDate endDate,

        Boolean clearEndDate) {
}
