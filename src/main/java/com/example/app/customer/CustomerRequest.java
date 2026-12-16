package com.example.app.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a customer, and for updating one with PATCH: on update, fields left out
 * (null) stay unchanged and "" clears an optional field.
 */
public record CustomerRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "고객사 이름을 입력해 주세요.")
        @Size(max = 100, message = "고객사 이름은 100자 이하로 입력해 주세요.")
        String name,

        @Pattern(regexp = "|[0-9-]{10,12}", message = "사업자등록번호는 숫자 10자리(예: 123-45-67890)로 입력해 주세요.")
        String businessNumber,

        @Size(max = 50, message = "담당자 이름은 50자 이하로 입력해 주세요.")
        String contactName,

        @Size(max = 30, message = "연락처는 30자 이하로 입력해 주세요.")
        String contactPhone,

        @Email(message = "담당자 이메일 형식이 올바르지 않습니다.")
        @Size(max = 100, message = "담당자 이메일은 100자 이하로 입력해 주세요.")
        String contactEmail,

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        String memo) {

    /** Validation group-free check used on create, where the name is required. */
    boolean hasName() {
        return name != null && !name.isBlank();
    }
}
