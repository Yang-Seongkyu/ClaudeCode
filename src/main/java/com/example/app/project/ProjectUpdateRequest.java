package com.example.app.project;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Request body for updating a project. Fields left out (null) stay unchanged.
 * the end date can't be removed (clearEndDate true is rejected); description "" clears it; clearCustomer true removes the customer;
 * color sets the bar color, autoColor true picks one of the type colors again.
 */
public record ProjectUpdateRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "프로젝트 이름을 입력해 주세요.")
        @Size(max = 100, message = "프로젝트 이름은 100자 이하로 입력해 주세요.")
        String name,

        ProjectType type,

        ProjectStatus status,

        LocalDate startDate,

        LocalDate endDate,

        Boolean clearEndDate,

        @Size(max = 500, message = "설명은 500자 이하로 입력해 주세요.")
        String description,

        Long customerId,

        Boolean clearCustomer,

        /** New bar color "#rrggbb". */
        @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "색상은 #RRGGBB 형식으로 골라 주세요.")
        String color,

        /** True picks a color of the project's type again (자동). */
        Boolean autoColor) {
}
