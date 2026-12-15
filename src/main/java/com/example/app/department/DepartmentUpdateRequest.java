package com.example.app.department;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for updating a department. Fields left out (null) stay unchanged;
 * parentId or leaderId 0 clears that field.
 */
public record DepartmentUpdateRequest(
        @Pattern(regexp = "(?s).*\\S.*", message = "부서 이름을 입력해 주세요.")
        @Size(max = 50, message = "부서 이름은 50자 이하로 입력해 주세요.")
        String name,

        Long parentId,

        Long leaderId) {
}
