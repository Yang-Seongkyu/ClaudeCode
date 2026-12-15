package com.example.app.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * One row of the "users" table.
 * ("user" is a reserved word in H2 and MySQL, so the table is named "users".)
 */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(length = 20)
    private String phone;

    /**
     * 직급 code such as "MANAGER" (see {@link JobGrade}); null when not set.
     * Kept as a plain string, not an enum column, so the table has no CHECK constraint:
     * new grades need no schema change, and the column can later point to a code table.
     */
    @Column(length = 30)
    private String grade;

    /** 담당업무(직책), free text such as "백엔드 개발 · 팀장"; null when not set. */
    @Column(length = 50)
    private String jobTitle;

    /** 부서 id (see Department); null when not set. */
    @Column(name = "department_id")
    private Long departmentId;

    /** 관리자: may manage everyone and the reference data. 팀장 and PM are not stored here. */
    @Column(name = "is_admin", nullable = false)
    private boolean admin;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected User() {
        // Required by JPA
    }

    public User(String name, String email, String phone) {
        this(name, email, phone, null, null);
    }

    public User(String name, String email, String phone, JobGrade grade, String jobTitle) {
        this.name = name;
        this.email = email;
        this.phone = phone;
        setGrade(grade);
        this.jobTitle = jobTitle;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    /** The stored grade code, e.g. "MANAGER"; null when not set. */
    public String getGrade() {
        return grade;
    }

    /** Korean name of the grade ("gradeLabel" in JSON); null when not set or the code is unknown. */
    public String getGradeLabel() {
        return JobGrade.fromCode(grade).map(JobGrade::label).orElse(null);
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public Long getDepartmentId() {
        return departmentId;
    }

    /** "admin" in JSON. */
    public boolean isAdmin() {
        return admin;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public void setGrade(JobGrade grade) {
        this.grade = grade == null ? null : grade.name();
    }

    public void setJobTitle(String jobTitle) {
        this.jobTitle = jobTitle;
    }

    public void setDepartmentId(Long departmentId) {
        this.departmentId = departmentId;
    }

    public void setAdmin(boolean admin) {
        this.admin = admin;
    }
}
