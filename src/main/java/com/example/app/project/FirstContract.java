package com.example.app.project;

import com.example.app.customer.ContractStatus;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * The first contract (최초 계약) given with a new non-internal project. status defaults to 협의 중
 * (NEGOTIATING), name to the project name, and the period to the project period.
 */
public record FirstContract(
        @Pattern(regexp = "(?s).*\\S.*", message = "계약명을 입력해 주세요.")
        @Size(max = 100, message = "계약명은 100자 이하로 입력해 주세요.")
        String name,

        /** NEGOTIATING (default) or SIGNED. */
        ContractStatus status,

        LocalDate signedDate,

        LocalDate startDate,

        LocalDate endDate,

        @PositiveOrZero(message = "계약 금액은 0원 이상으로 입력해 주세요.")
        Long amount,

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        String memo) {
}
