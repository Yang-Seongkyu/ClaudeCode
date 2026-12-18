package com.example.app.project;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Request body for creating a project. status defaults to PLANNED; createdBy is who makes it.
 * A 사내 (internal) project has no customer, and contract may be left out: it then gets a signed 0원
 * contract for the project period. Any other project needs customerId and contract, its first contract
 * (협의 중 is enough). color is optional: without it the project gets one of its type's colors.
 */
public record ProjectRequest(
        @NotBlank(message = "프로젝트 이름을 입력해 주세요.")
        @Size(max = 100, message = "프로젝트 이름은 100자 이하로 입력해 주세요.")
        String name,

        @NotNull(message = "프로젝트 유형(SI 또는 SM)을 골라 주세요.")
        ProjectType type,

        ProjectStatus status,

        @NotNull(message = "시작일을 입력해 주세요.")
        LocalDate startDate,

        @NotNull(message = "종료일을 입력해 주세요.")
        LocalDate endDate,

        @Size(max = 500, message = "설명은 500자 이하로 입력해 주세요.")
        String description,

        /** The user creating it (the page's "현재 사용자"); optional. */
        Long createdBy,

        /** The customer (고객사); required unless internal. */
        Long customerId,

        /** True for 사내 work; defaults to false. */
        Boolean internal,

        @Valid
        FirstContract contract,

        /** Bar color "#rrggbb"; optional: left out, one of the type's colors is picked (SI blue, SM light red). */
        @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "색상은 #RRGGBB 형식으로 골라 주세요.")
        String color) {
}
