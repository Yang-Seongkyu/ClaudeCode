package com.example.app.user;

import com.example.app.attendance.AttendanceCorrectionRepository;
import com.example.app.attendance.AttendanceRecordRepository;
import com.example.app.department.DepartmentRepository;
import com.example.app.project.ProjectAssignmentRepository;
import com.example.app.project.ProjectRepository;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for users; the controller calls this, and this calls the repository. */
@Service
@Transactional
public class UserService {

    private final UserRepository repository;
    private final DepartmentRepository departmentRepository;
    private final ProjectAssignmentRepository assignmentRepository;
    private final AttendanceRecordRepository attendanceRepository;
    private final AttendanceCorrectionRepository correctionRepository;
    private final ProjectRepository projectRepository;

    public UserService(UserRepository repository, DepartmentRepository departmentRepository,
            ProjectAssignmentRepository assignmentRepository, AttendanceRecordRepository attendanceRepository,
            AttendanceCorrectionRepository correctionRepository, ProjectRepository projectRepository) {
        this.repository = repository;
        this.departmentRepository = departmentRepository;
        this.assignmentRepository = assignmentRepository;
        this.attendanceRepository = attendanceRepository;
        this.correctionRepository = correctionRepository;
        this.projectRepository = projectRepository;
    }

    @Transactional(readOnly = true)
    public List<User> findAll() {
        return repository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public User findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "사용자 " + id + "을(를) 찾을 수 없습니다."));
    }

    public User create(UserRequest request) {
        String email = request.email().trim();
        requireUnusedEmail(email);
        User user = new User(
                request.name().trim(),
                email,
                blankToNull(request.phone()),
                parseGrade(request.grade()),
                blankToNull(request.jobTitle()));
        user.setDepartmentId(requireDepartment(request.departmentId()));
        user.setAdmin(Boolean.TRUE.equals(request.admin()));
        return repository.save(user);
    }

    public User update(Long id, UserUpdateRequest request) {
        User user = findById(id);
        if (request.name() != null) {
            user.setName(request.name().trim());
        }
        if (request.email() != null) {
            String email = request.email().trim();
            if (!email.equals(user.getEmail())) {
                requireUnusedEmail(email);
                user.setEmail(email);
            }
        }
        if (request.phone() != null) {
            user.setPhone(blankToNull(request.phone()));
        }
        if (request.grade() != null) {
            user.setGrade(parseGrade(request.grade()));
        }
        if (request.jobTitle() != null) {
            user.setJobTitle(blankToNull(request.jobTitle()));
        }
        if (request.departmentId() != null) {
            Long departmentId = request.departmentId() == 0 ? null : request.departmentId();
            user.setDepartmentId(requireDepartment(departmentId));
        }
        if (request.admin() != null) {
            user.setAdmin(request.admin());
        }
        return user; // Saved automatically when the transaction ends
    }

    public void delete(Long id) {
        User user = findById(id);
        if (assignmentRepository.existsByUserId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "프로젝트에 배정된 직원은 삭제할 수 없습니다. 먼저 배정을 지워 주세요.");
        }
        if (attendanceRepository.existsByUserId(id) || correctionRepository.existsByApproverId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "근태 기록이 있거나 정정 요청을 처리한 직원은 삭제할 수 없습니다.");
        }
        departmentRepository.clearLeader(id);
        projectRepository.clearCreator(id); // its projects become admin-only to edit // A deleted user can't stay 팀장 of a department
        repository.delete(user);
    }

    private Long requireDepartment(Long departmentId) {
        if (departmentId != null && !departmentRepository.existsById(departmentId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "부서 " + departmentId + "을(를) 찾을 수 없습니다.");
        }
        return departmentId;
    }

    private void requireUnusedEmail(String email) {
        if (repository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "이미 등록된 이메일입니다: " + email);
        }
    }

    /** "" or null means no grade; an unknown code is a 400. */
    private static JobGrade parseGrade(String code) {
        String value = blankToNull(code);
        if (value == null) {
            return null;
        }
        return JobGrade.fromCode(value).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "알 수 없는 직급입니다: " + value));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
