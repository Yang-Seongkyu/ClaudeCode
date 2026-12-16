package com.example.app.project;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    boolean existsByName(String name);

    boolean existsByCustomerId(Long customerId);

    /** Highest 프로젝트 번호 with the given prefix such as "2027-SM-", or null. */
    @Query("SELECT MAX(p.code) FROM Project p WHERE p.code LIKE CONCAT(:prefix, '%')")
    String maxCodeWithPrefix(@Param("prefix") String prefix);

    List<Project> findByCustomerId(Long customerId);

    /** Forgets a deleted user as creator; those projects become admin-only to edit. */
    @Modifying
    @Query("UPDATE Project p SET p.createdBy = NULL WHERE p.createdBy = :userId")
    int clearCreator(@Param("userId") Long userId);
}
