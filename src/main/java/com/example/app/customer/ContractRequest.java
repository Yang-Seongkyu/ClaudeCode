package com.example.app.customer;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Request body for creating a contract (POST /projects/{id}/contracts) and for updating one
 * (PATCH /contracts/{id}). On update, fields left out (null) stay unchanged; clearAmount and
 * clearSignedDate remove those values and memo "" clears the memo.
 * parentContractId is required for a CHANGE contract (the contract it changes, whose amount it replaces);
 * terminatedDate is required when the status is TERMINATED.
 * On create, name, startDate and endDate are required; kind defaults to INITIAL and status to NEGOTIATING.
 */
public record ContractRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "계약명을 입력해 주세요.")
        @Size(max = 100, message = "계약명은 100자 이하로 입력해 주세요.")
        String name,

        ContractKind kind,

        ContractStatus status,

        LocalDate signedDate,

        LocalDate startDate,

        LocalDate endDate,

        @PositiveOrZero(message = "계약 금액은 0원 이상으로 입력해 주세요.")
        Long amount,

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        String memo,

        Long parentContractId,

        LocalDate terminatedDate,

        Boolean clearAmount,

        Boolean clearSignedDate) {
}
