package com.example.app.department;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * One row of the "departments" table (부서). Created by Flyway migration V2.
 *
 * <p>The parent department and the 팀장 (leader, a user) are kept as plain ids, like the
 * rest of this app's JSON: {"id": 1, "name": "개발1팀", "parentId": null, "leaderId": 3}.
 */
@Entity
@Table(name = "departments")
public class Department {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    /** Upper department; null for a top-level one. */
    @Column(name = "parent_id")
    private Long parentId;

    /** 팀장: the user in charge of this department; null when not set. */
    @Column(name = "leader_id")
    private Long leaderId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Department() {
        // Required by JPA
    }

    public Department(String name, Long parentId, Long leaderId) {
        this.name = name;
        this.parentId = parentId;
        this.leaderId = leaderId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public Long getParentId() {
        return parentId;
    }

    public Long getLeaderId() {
        return leaderId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public void setLeaderId(Long leaderId) {
        this.leaderId = leaderId;
    }
}
