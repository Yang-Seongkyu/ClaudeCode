package com.example.app.department;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface DepartmentRepository extends JpaRepository<Department, Long> {

    boolean existsByName(String name);

    boolean existsByParentId(Long parentId);

    /** Used before a user is deleted, so no department keeps pointing at them as 팀장. */
    @Modifying
    @Query("update Department d set d.leaderId = null where d.leaderId = :userId")
    int clearLeader(Long userId);
}
