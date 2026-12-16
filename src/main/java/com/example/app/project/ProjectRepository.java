package com.example.app.project;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    boolean existsByName(String name);

    boolean existsByCustomerId(Long customerId);

    List<Project> findByCustomerId(Long customerId);

    /** Forgets a deleted user as creator; those projects become admin-only to edit. */
    @Modifying
    @Query("UPDATE Project p SET p.createdBy = NULL WHERE p.createdBy = :userId")
    int clearCreator(@Param("userId") Long userId);
}
