package com.example.app.project;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One row of "project_assignments" (프로젝트 배정): a user on a project for a period.
 * Dates are inclusive at both ends. The end date is required since V9 (it defaults to the project end).
 */
@Entity
@Table(name = "project_assignments")
public class ProjectAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AssignmentRole role;

    /** 상주: works at the client's site. Only for SI projects. */
    @Column(name = "on_site", nullable = false)
    private boolean onSite;

    /** 투입률 in percent, 1 to 100. */
    @Column(nullable = false)
    private int allocation;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Required since V9; left out on a request, it is the project's end date. */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ProjectAssignment() {
        // Required by JPA
    }

    public ProjectAssignment(Long projectId, Long userId, AssignmentRole role, boolean onSite, int allocation,
            LocalDate startDate, LocalDate endDate) {
        this.projectId = projectId;
        this.userId = userId;
        this.role = role;
        this.onSite = onSite;
        this.allocation = allocation;
        this.startDate = startDate;
        this.endDate = endDate;
        this.createdAt = LocalDateTime.now();
    }

    /** True when the two periods share at least one day (both ends inclusive, null end = forever). */
    public boolean overlaps(LocalDate otherStart, LocalDate otherEnd) {
        boolean startsBeforeOtherEnds = otherEnd == null || !startDate.isAfter(otherEnd);
        boolean endsAfterOtherStarts = endDate == null || !endDate.isBefore(otherStart);
        return startsBeforeOtherEnds && endsAfterOtherStarts;
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public Long getUserId() { return userId; }
    public AssignmentRole getRole() { return role; }
    public boolean isOnSite() { return onSite; }
    public int getAllocation() { return allocation; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setRole(AssignmentRole role) { this.role = role; }
    public void setOnSite(boolean onSite) { this.onSite = onSite; }
    public void setAllocation(int allocation) { this.allocation = allocation; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
}
