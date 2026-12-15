package com.example.app.project;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * An assignment as the API returns it. warnings is filled after a save when the user's total
 * 투입률 goes over 100% on some days; the save still happens.
 */
public record AssignmentResponse(
        Long id,
        Long projectId,
        Long userId,
        AssignmentRole role,
        boolean onSite,
        int allocation,
        LocalDate startDate,
        LocalDate endDate,
        LocalDateTime createdAt,
        List<String> warnings) {

    static AssignmentResponse of(ProjectAssignment a, List<String> warnings) {
        return new AssignmentResponse(a.getId(), a.getProjectId(), a.getUserId(), a.getRole(), a.isOnSite(),
                a.getAllocation(), a.getStartDate(), a.getEndDate(), a.getCreatedAt(), warnings);
    }

    static AssignmentResponse of(ProjectAssignment a) {
        return of(a, List.of());
    }
}
