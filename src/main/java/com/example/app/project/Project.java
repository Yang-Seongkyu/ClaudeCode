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

/** One row of the "projects" table (프로젝트). Created by Flyway migration V4. */
@Entity
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 프로젝트 번호 such as 2027-SM-001 (start year, type, sequence); set at creation, never changed. */
    @Column(nullable = false, unique = true, updatable = false, length = 20)
    private String code;

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private ProjectType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProjectStatus status;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** Required since V9: an SM term that goes on is a new project, so every project ends. */
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(length = 500)
    private String description;

    /** The user who created the project; null for projects made before V6 or whose creator was deleted. */
    @Column(name = "created_by")
    private Long createdBy;

    /** The customer (고객사) the project is for; null when not set. Fixed once the project has contracts. */
    @Column(name = "customer_id")
    private Long customerId;

    /** 사내 프로젝트: no customer, and only 0원 contracts. Fixed at creation. */
    @Column(nullable = false, updatable = false)
    private boolean internal;

    /** Bar color "#rrggbb" (V10). Chosen at creation or picked from the type's family; null for older projects. */
    @Column(length = 7)
    private String color;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Project() {
        // Required by JPA
    }

    public Project(String code, String name, ProjectType type, ProjectStatus status, LocalDate startDate, LocalDate endDate,
            String description, Long createdBy, Long customerId, boolean internal) {
        this.internal = internal;
        this.code = code;
        this.name = name;
        this.customerId = customerId;
        this.createdBy = createdBy;
        this.type = type;
        this.status = status;
        this.startDate = startDate;
        this.endDate = endDate;
        this.description = description;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public ProjectType getType() { return type; }
    public ProjectStatus getStatus() { return status; }
    public String getStatusLabel() { return status.label(); }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getDescription() { return description; }
    public Long getCreatedBy() { return createdBy; }
    public Long getCustomerId() { return customerId; }
    public boolean isInternal() { return internal; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getColor() { return color; }
    /** The stored color, or for an older project without one a stable color of its type's family. */
    public String getDisplayColor() { return color != null ? color : ProjectColors.fallback(type, id); }

    public void setName(String name) { this.name = name; }
    public void setType(ProjectType type) { this.type = type; }
    public void setStatus(ProjectStatus status) { this.status = status; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public void setDescription(String description) { this.description = description; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public void setColor(String color) { this.color = color; }
}
