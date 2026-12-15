package com.example.app.department;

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
 * REST API for departments (부서).
 *
 * <pre>
 * GET    /departments        list all (oldest first)
 * GET    /departments/{id}   get one
 * POST   /departments        create   {"name": "개발1팀", "parentId": null, "leaderId": 3}
 * PATCH  /departments/{id}   update   any of name / parentId / leaderId (0 clears parentId or leaderId)
 * DELETE /departments/{id}   delete   (409 while users or sub-departments belong to it)
 * </pre>
 *
 * Errors: 400 invalid input or unknown parent / leader, 404 unknown id, 409 duplicate name or in use.
 */
@RestController
@RequestMapping("/departments")
public class DepartmentController {

    private final DepartmentService service;

    public DepartmentController(DepartmentService service) {
        this.service = service;
    }

    @GetMapping
    public List<Department> list() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public Department get(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Department create(@Valid @RequestBody DepartmentRequest request) {
        return service.create(request);
    }

    @PatchMapping("/{id}")
    public Department update(@PathVariable Long id, @Valid @RequestBody DepartmentUpdateRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
