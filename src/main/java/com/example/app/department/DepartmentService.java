package com.example.app.department;

import com.example.app.user.UserRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for departments (부서). */
@Service
@Transactional
public class DepartmentService {

    private final DepartmentRepository repository;
    private final UserRepository userRepository;

    public DepartmentService(DepartmentRepository repository, UserRepository userRepository) {
        this.repository = repository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<Department> findAll() {
        return repository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public Department findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "부서 " + id + "을(를) 찾을 수 없습니다."));
    }

    public Department create(DepartmentRequest request) {
        String name = request.name().trim();
        requireUnusedName(name);
        return repository.save(new Department(
                name, requireParent(request.parentId()), requireLeader(request.leaderId())));
    }

    public Department update(Long id, DepartmentUpdateRequest request) {
        Department department = findById(id);
        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equals(department.getName())) {
                requireUnusedName(name);
                department.setName(name);
            }
        }
        if (request.parentId() != null) {
            Long parentId = zeroToNull(request.parentId());
            requireNoCycle(id, parentId);
            department.setParentId(requireParent(parentId));
        }
        if (request.leaderId() != null) {
            department.setLeaderId(requireLeader(zeroToNull(request.leaderId())));
        }
        return department;
    }

    public void delete(Long id) {
        Department department = findById(id);
        if (userRepository.existsByDepartmentId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "소속 직원이 있는 부서는 삭제할 수 없습니다. 먼저 직원의 부서를 바꿔 주세요.");
        }
        if (repository.existsByParentId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "하위 부서가 있는 부서는 삭제할 수 없습니다.");
        }
        repository.delete(department);
    }

    private void requireUnusedName(String name) {
        if (repository.existsByName(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 있는 부서 이름입니다: " + name);
        }
    }

    private Long requireParent(Long parentId) {
        if (parentId != null && !repository.existsById(parentId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "상위 부서 " + parentId + "을(를) 찾을 수 없습니다.");
        }
        return parentId;
    }

    private Long requireLeader(Long leaderId) {
        if (leaderId != null && !userRepository.existsById(leaderId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "팀장으로 지정할 사용자 " + leaderId + "을(를) 찾을 수 없습니다.");
        }
        return leaderId;
    }

    /** A department can't sit under itself or under one of its own sub-departments. */
    private void requireNoCycle(Long id, Long parentId) {
        Long current = parentId;
        int steps = 0;
        while (current != null && steps++ < 100) {
            if (current.equals(id)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "자기 자신이나 하위 부서를 상위 부서로 지정할 수 없습니다.");
            }
            current = repository.findById(current).map(Department::getParentId).orElse(null);
        }
    }

    private static Long zeroToNull(Long value) {
        return value == 0 ? null : value;
    }
}
