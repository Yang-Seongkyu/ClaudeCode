package com.example.app.customer;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContractRepository extends JpaRepository<Contract, Long> {

    List<Contract> findByProjectIdOrderByStartDateAscIdAsc(Long projectId);

    List<Contract> findByProjectIdInOrderByStartDateAscIdAsc(List<Long> projectIds);

    boolean existsByProjectId(Long projectId);
}
