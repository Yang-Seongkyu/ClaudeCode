package com.example.app.project;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for projects (프로젝트) and their assignments (배정).
 *
 * <pre>
 * GET    /projects                      list all
 * POST   /projects                      create {"name", "type": "SI"|"SM", "status", "startDate", "endDate", "description"}
 * GET    /projects/{id}                 get one
 * PATCH  /projects/{id}                 update any field (the end date is required and can't be cleared)
 * DELETE /projects/{id}                 delete (409 while it has assignments)
 * GET    /projects/{id}/assignments     assignments of a project
 * POST   /projects/{id}/assignments     assign {"userId", "role": "PM"|"MEMBER", "onSite", "allocation", "startDate", "endDate"}
 * GET    /assignments?userId=3          assignments of a user (all without userId)
 * PATCH  /assignments/{id}              change role / onSite / allocation / dates
 * DELETE /assignments/{id}              remove
 * </pre>
 *
 * Saved assignments come back with "warnings" when the user's total 투입률 is over 100% on some days.
 * Errors: 400 invalid input or period, 404 unknown id, 409 rule broken (see {@link ProjectService}).
 */
@RestController
public class ProjectController {

    private final ProjectService service;

    public ProjectController(ProjectService service) {
        this.service = service;
    }

    @GetMapping("/projects")
    public List<Project> list() {
        return service.findAll();
    }

    @GetMapping("/projects/{id}")
    public Project get(@PathVariable Long id) {
        return service.findById(id);
    }

    @PostMapping("/projects")
    @ResponseStatus(HttpStatus.CREATED)
    public Project create(@Valid @RequestBody ProjectRequest request) {
        return service.create(request);
    }

    @PatchMapping("/projects/{id}")
    public Project update(@PathVariable Long id, @Valid @RequestBody ProjectUpdateRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/projects/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    @GetMapping("/projects/{id}/assignments")
    public List<AssignmentResponse> assignmentsOfProject(@PathVariable Long id) {
        return service.assignmentsOfProject(id).stream().map(AssignmentResponse::of).toList();
    }

    @PostMapping("/projects/{id}/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentResponse assign(@PathVariable Long id, @Valid @RequestBody AssignmentRequest request) {
        return service.assign(id, request);
    }

    @GetMapping("/assignments")
    public List<AssignmentResponse> assignments(@RequestParam(required = false) Long userId) {
        return service.allAssignments(userId).stream().map(AssignmentResponse::of).toList();
    }

    @PatchMapping("/assignments/{id}")
    public AssignmentResponse updateAssignment(@PathVariable Long id,
            @Valid @RequestBody AssignmentUpdateRequest request) {
        return service.updateAssignment(id, request);
    }

    @DeleteMapping("/assignments/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssignment(@PathVariable Long id) {
        service.deleteAssignment(id);
    }
}
