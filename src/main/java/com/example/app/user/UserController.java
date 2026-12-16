package com.example.app.user;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for users.
 *
 * <pre>
 * GET    /users         list all (oldest first)
 * GET    /users/grades  직급 choices, lowest first: [{"code": "INTERN", "label": "인턴", "rank": 1}, ...]
 * GET    /users/{id}    get one
 * POST   /users         create   {"name": "홍길동", "email": "hong@example.com", "phone": "010-1234-5678",
 *                                 "grade": "MANAGER", "jobTitle": "백엔드 개발"}
 * PATCH  /users/{id}    update   any of name / email / phone / grade / jobTitle / departmentId / admin
 *                                ("" clears phone, grade or jobTitle; departmentId 0 clears the department)
 * DELETE /users/{id}   delete
 * </pre>
 *
 * Errors come back as problem details (see {@link UserApiExceptionHandler}):
 * 400 invalid input (including an unknown grade code), 404 unknown id, 409 email already in use.
 */
@RestController
@RequestMapping("/users")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @GetMapping
    public List<User> list() {
        return service.findAll();
    }

    @GetMapping("/grades")
    public List<JobGrade.Option> grades() {
        return JobGrade.options();
    }

    @GetMapping("/{id}")
    public User get(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public User create(@Valid @RequestBody UserRequest request) {
        return service.create(request);
    }

    @PatchMapping("/{id}")
    public User update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
