package com.example.app.project;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Request body for creating a project. status defaults to PLANNED; createdBy is who makes it. */
public record ProjectRequest(
        @NotBlank(message = "프로젝트 이름을 입력해 주세요.")
        @Size(max = 100, message = "프로젝트 이름은 100자 이하로 입력해 주세요.")
        String name,

        @NotNull(message = "프로젝트 유형(SI 또는 SM)을 골라 주세요.")
        ProjectType type,

        ProjectStatus status,

        @NotNull(message = "시작일을 입력해 주세요.")
        LocalDate startDate,

        LocalDate endDate,

        @Size(max = 500, message = "설명은 500자 이하로 입력해 주세요.")
        String description,

        /** The user creating it (the page's "현재 사용자"); optional. */
        Long createdBy,

        /** The customer (고객사); optional. */
        Long customerId) {
}
