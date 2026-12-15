package com.example.app.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a user:
 * {"name": "...", "email": "...", "phone": "...", "grade": "MANAGER", "jobTitle": "...",
 *  "departmentId": 1, "admin": false}
 * Limits match the columns in {@link User}. phone, grade and jobTitle are optional.
 */
public record UserRequest(
        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 50, message = "이름은 50자 이하로 입력해 주세요.")
        String name,

        @NotBlank(message = "이메일을 입력해 주세요.")
        @Email(message = "이메일 형식이 올바르지 않습니다.")
        @Size(max = 100, message = "이메일은 100자 이하로 입력해 주세요.")
        String email,

        @Size(max = 20, message = "전화번호는 20자 이하로 입력해 주세요.")
        String phone,

        /** 직급 code from GET /users/grades, e.g. "MANAGER"; checked in UserService. */
        String grade,

        @Size(max = 50, message = "담당업무(직책)는 50자 이하로 입력해 주세요.")
        String jobTitle,

        /** 부서 id from GET /departments; optional. */
        Long departmentId,

        /** 관리자 여부; optional, false when left out. */
        Boolean admin) {
}
