package com.example.app.project;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectAssignmentRepository extends JpaRepository<ProjectAssignment, Long> {

    List<ProjectAssignment> findByProjectIdOrderByStartDateAscIdAsc(Long projectId);

    List<ProjectAssignment> findByUserIdOrderByStartDateAscIdAsc(Long userId);

    boolean existsByProjectId(Long projectId);

    boolean existsByUserId(Long userId);
}
