package com.example.app.department;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a department: {"name": "개발1팀", "parentId": null, "leaderId": 3}.
 * parentId and leaderId are optional and must name an existing department / user.
 */
public record DepartmentRequest(
        @NotBlank(message = "부서 이름을 입력해 주세요.")
        @Size(max = 50, message = "부서 이름은 50자 이하로 입력해 주세요.")
        String name,

        Long parentId,

        Long leaderId) {
}
