package com.example.app.project;

import com.example.app.customer.Contract;
import com.example.app.customer.ContractKind;
import com.example.app.customer.ContractRepository;
import com.example.app.customer.ContractRequest;
import com.example.app.customer.ContractService;
import com.example.app.customer.ContractStatus;
import com.example.app.customer.CustomerRepository;
import com.example.app.user.UserRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Business logic for projects (프로젝트) and assignments (배정). Every save re-checks the rules:
 *
 * <ul>
 *   <li>Dates are inclusive at both ends. Every project has an end date; an assignment without one ends with
 *       its project. Start must not be after end.
 *   <li>An assignment must lie within its project's period.
 *   <li>Only SI assignments can be on-site (상주). An on-site SI assignment can't overlap any other
 *       assignment of the same user, SM included.
 *   <li>A project has at most one PM, and a user can't be on the same project twice at the same time.
 *   <li>A COMPLETED project is read-only (only its status may change); ON_HOLD stays editable.
 *   <li>The type (SI/SM) can't change once the project has assignments.
 *   <li>A total 투입률 over 100% is allowed but returned as a warning.
 *   <li>Every project is created with its first contract. A 사내 (internal) project has no customer and its
 *       contracts are 0원 (signed by default); any other project needs a customer, which can't be cleared,
 *       and its first contract may still be 협의 중. Deleting a project deletes its contracts, unless a
 *       customer project has a signed or terminated one.
 *   <li>Each project gets a 프로젝트 번호 (start year-type-sequence, e.g. 2027-SM-001) at creation that never changes.
 *   <li>The customer (고객사) can't change once the project has signed or terminated contracts (negotiating
 *       ones follow the new customer), can't be cleared while it has any contract, and a project with
 *       contracts can't be deleted.
 * </ul>
 */
@Service
@Transactional
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectAssignmentRepository assignments;
    private final UserRepository users;
    private final CustomerRepository customers;
    private final ContractRepository contracts;
    private final ContractService contractService;

    public ProjectService(ProjectRepository projects, ProjectAssignmentRepository assignments, UserRepository users,
            CustomerRepository customers, ContractRepository contracts, ContractService contractService) {
        this.contractService = contractService;
        this.projects = projects;
        this.assignments = assignments;
        this.users = users;
        this.customers = customers;
        this.contracts = contracts;
    }

    // ----- projects -----

    @Transactional(readOnly = true)
    public List<Project> findAll() {
        return projects.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public Project findById(Long id) {
        return projects.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "프로젝트 " + id + "을(를) 찾을 수 없습니다."));
    }

    public Project create(ProjectRequest request) {
        String name = request.name().trim();
        requireUnusedName(name);
        requirePeriod(request.startDate(), request.endDate(), "프로젝트");
        ProjectStatus status = request.status() == null ? ProjectStatus.PLANNED : request.status();
        if (request.createdBy() != null && !users.existsById(request.createdBy())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "직원 " + request.createdBy() + "을(를) 찾을 수 없습니다.");
        }
        boolean internal = Boolean.TRUE.equals(request.internal());
        if (internal && request.customerId() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사내 프로젝트에는 고객사를 넣지 않습니다.");
        }
        if (!internal && request.customerId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "고객사를 골라 주세요. 회사 내부 일이라면 사내 프로젝트로 표시해 주세요.");
        }
        if (!internal && request.contract() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "첫 계약을 입력해 주세요. 협의 중이어도 됩니다.");
        }
        requireCustomer(request.customerId());
        // A project created as COMPLETED gets its first contract while still open, then is completed.
        ProjectStatus initial = status == ProjectStatus.COMPLETED ? ProjectStatus.PLANNED : status;
        Project project = projects.save(new Project(nextCode(request.type(), request.startDate()), name,
                request.type(), initial, request.startDate(), request.endDate(), blankToNull(request.description()),
                request.createdBy(), request.customerId(), internal));
        project.setColor(request.color() != null ? request.color().toLowerCase() : autoColor(project.getType()));
        FirstContract c = request.contract() != null ? request.contract()
                : new FirstContract(name + " (사내)", ContractStatus.SIGNED, null, null, null, 0L, "사내 프로젝트");
        if (c.status() == ContractStatus.TERMINATED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "첫 계약은 협의 중이나 체결로 넣어 주세요.");
        }
        ContractStatus contractStatus = c.status() != null ? c.status()
                : internal ? ContractStatus.SIGNED : ContractStatus.NEGOTIATING;
        Long amount = internal && c.amount() == null ? Long.valueOf(0) : c.amount();
        contractService.create(project.getId(), new ContractRequest(
                c.name() != null ? c.name() : name, ContractKind.INITIAL, contractStatus, c.signedDate(),
                c.startDate() != null ? c.startDate() : project.getStartDate(),
                c.endDate() != null ? c.endDate() : project.getEndDate(),
                amount, c.memo(), null, null, null, null));
        project.setStatus(status);
        return project;
    }

    public Project update(Long id, ProjectUpdateRequest request) {
        Project project = findById(id);
        if (project.getStatus() == ProjectStatus.COMPLETED && changesMoreThanStatus(request)) {
            throw conflict("완료된 프로젝트는 고칠 수 없습니다. 먼저 상태를 바꿔 주세요.");
        }
        if (request.name() != null) {
            String name = request.name().trim();
            if (!name.equals(project.getName())) {
                requireUnusedName(name);
                project.setName(name);
            }
        }
        Long customerId = Boolean.TRUE.equals(request.clearCustomer()) ? null
                : request.customerId() != null ? request.customerId() : project.getCustomerId();
        if (!Objects.equals(customerId, project.getCustomerId())) {
            if (project.isInternal()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사내 프로젝트에는 고객사를 넣지 않습니다.");
            }
            if (customerId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "사내가 아닌 프로젝트는 고객사를 비울 수 없습니다.");
            }
            if (customerId == null ? contracts.existsByProjectId(id)
                    : contracts.existsByProjectIdAndStatusNot(id, ContractStatus.NEGOTIATING)) {
                throw conflict(customerId == null ? "계약이 있는 프로젝트는 고객사를 비울 수 없습니다."
                        : "체결·해지된 계약이 있는 프로젝트는 고객사를 바꿀 수 없습니다.");
            }
            requireCustomer(customerId);
            project.setCustomerId(customerId);
        }
        if (request.type() != null && request.type() != project.getType()) {
            if (assignments.existsByProjectId(id)) {
                throw conflict("배정이 있는 프로젝트는 유형(SI/SM)을 바꿀 수 없습니다.");
            }
            boolean auto = project.getColor() == null || ProjectColors.inPalette(project.getType(), project.getColor());
            project.setType(request.type());
            if (auto && request.color() == null) project.setColor(autoColor(request.type()));
        }
        if (request.color() != null) {
            project.setColor(request.color().toLowerCase());
        } else if (Boolean.TRUE.equals(request.autoColor())) {
            project.setColor(autoColor(project.getType()));
        }
        LocalDate start = request.startDate() != null ? request.startDate() : project.getStartDate();
        if (Boolean.TRUE.equals(request.clearEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "프로젝트 종료일은 비울 수 없습니다.");
        }
        LocalDate end = request.endDate() != null ? request.endDate() : project.getEndDate();
        requirePeriod(start, end, "프로젝트");
        for (ProjectAssignment a : assignments.findByProjectIdOrderByStartDateAscIdAsc(id)) {
            if (!within(a.getStartDate(), a.getEndDate(), start, end)) {
                throw conflict("새 기간 밖에 있는 배정이 있어요. 먼저 배정 기간을 바꿔 주세요.");
            }
        }
        project.setStartDate(start);
        project.setEndDate(end);
        if (request.description() != null) project.setDescription(blankToNull(request.description()));
        if (request.status() != null) project.setStatus(request.status());
        return project;
    }

    public void delete(Long id) {
        Project project = findById(id);
        if (assignments.existsByProjectId(id)) {
            throw conflict("배정이 있는 프로젝트는 삭제할 수 없습니다. 먼저 배정을 지워 주세요.");
        }
        // Its contracts go with it while they are only 협의 중 (or a 사내 project's 0원 ones); a customer
        // project with a signed or terminated contract stays.
        if (!project.isInternal() && contracts.existsByProjectIdAndStatusNot(id, ContractStatus.NEGOTIATING)) {
            throw conflict("체결·해지된 계약이 있는 프로젝트는 삭제할 수 없습니다.");
        }
        List<Contract> own = contracts.findByProjectIdOrderByStartDateAscIdAsc(id);
        contracts.deleteAll(own.stream().filter(c -> c.getParentContractId() != null).toList());
        contracts.deleteAll(own.stream().filter(c -> c.getParentContractId() == null).toList());
        contracts.flush();
        projects.delete(project);
    }

    // ----- assignments -----

    @Transactional(readOnly = true)
    public List<ProjectAssignment> assignmentsOfProject(Long projectId) {
        findById(projectId);
        return assignments.findByProjectIdOrderByStartDateAscIdAsc(projectId);
    }

    @Transactional(readOnly = true)
    public List<ProjectAssignment> allAssignments(Long userId) {
        if (userId != null) return assignments.findByUserIdOrderByStartDateAscIdAsc(userId);
        return assignments.findAll(Sort.by("startDate", "id"));
    }

    public AssignmentResponse assign(Long projectId, AssignmentRequest request) {
        Project project = findById(projectId);
        if (!users.existsById(request.userId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "직원 " + request.userId() + "을(를) 찾을 수 없습니다.");
        }
        AssignmentRole role = request.role() == null ? AssignmentRole.MEMBER : request.role();
        boolean onSite = Boolean.TRUE.equals(request.onSite());
        LocalDate end = request.endDate() != null ? request.endDate() : project.getEndDate();
        checkAssignment(project, null, request.userId(), role, onSite, request.startDate(), end);
        ProjectAssignment saved = assignments.save(new ProjectAssignment(projectId, request.userId(), role, onSite,
                request.allocation(), request.startDate(), end));
        return AssignmentResponse.of(saved, overloadWarnings(saved));
    }

    public AssignmentResponse updateAssignment(Long id, AssignmentUpdateRequest request) {
        ProjectAssignment a = findAssignment(id);
        Project project = findById(a.getProjectId());
        AssignmentRole role = request.role() != null ? request.role() : a.getRole();
        boolean onSite = request.onSite() != null ? request.onSite() : a.isOnSite();
        LocalDate start = request.startDate() != null ? request.startDate() : a.getStartDate();
        LocalDate end = Boolean.TRUE.equals(request.clearEndDate()) ? project.getEndDate()
                : request.endDate() != null ? request.endDate() : a.getEndDate();
        checkAssignment(project, id, a.getUserId(), role, onSite, start, end);
        a.setRole(role);
        a.setOnSite(onSite);
        if (request.allocation() != null) a.setAllocation(request.allocation());
        a.setStartDate(start);
        a.setEndDate(end);
        return AssignmentResponse.of(a, overloadWarnings(a));
    }

    public void deleteAssignment(Long id) {
        ProjectAssignment a = findAssignment(id);
        requireEditable(findById(a.getProjectId()));
        assignments.delete(a);
    }

    private ProjectAssignment findAssignment(Long id) {
        return assignments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "배정 " + id + "을(를) 찾을 수 없습니다."));
    }

    /** All assignment rules; selfId is the assignment being changed (null when new). */
    private void checkAssignment(Project project, Long selfId, Long userId, AssignmentRole role, boolean onSite,
            LocalDate start, LocalDate end) {
        requireEditable(project);
        requirePeriod(start, end, "배정");
        if (!within(start, end, project.getStartDate(), project.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "배정 기간이 프로젝트 기간(" + period(project.getStartDate(), project.getEndDate()) + ")을 벗어납니다.");
        }
        if (onSite && project.getType() != ProjectType.SI) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "상주는 SI 프로젝트에서만 지정할 수 있습니다.");
        }
        for (ProjectAssignment other : assignments.findByProjectIdOrderByStartDateAscIdAsc(project.getId())) {
            if (other.getId().equals(selfId)) continue;
            if (role == AssignmentRole.PM && other.getRole() == AssignmentRole.PM) {
                throw conflict("이 프로젝트에는 이미 PM이 있습니다. PM은 프로젝트당 1명입니다.");
            }
            if (other.getUserId().equals(userId) && other.overlaps(start, end)) {
                throw conflict("같은 직원이 이 프로젝트에 겹치는 기간으로 이미 배정되어 있습니다.");
            }
        }
        for (ProjectAssignment other : assignments.findByUserIdOrderByStartDateAscIdAsc(userId)) {
            if (other.getId().equals(selfId) || other.getProjectId().equals(project.getId())) continue;
            if (!other.overlaps(start, end)) continue;
            String otherName = projects.findById(other.getProjectId()).map(Project::getName).orElse("다른 프로젝트");
            if (onSite) {
                throw conflict("상주 SI 기간에는 다른 프로젝트에 배정할 수 없습니다. 겹치는 배정: " + otherName
                        + " (" + period(other.getStartDate(), other.getEndDate()) + ")");
            }
            if (other.isOnSite()) {
                throw conflict("이 기간에 상주 SI 프로젝트 " + otherName + "에 배정되어 있어 다른 배정을 할 수 없습니다. ("
                        + period(other.getStartDate(), other.getEndDate()) + ")");
            }
        }
    }

    /** Periods where the user's total 투입률 is over 100%, limited to those touching the saved assignment. */
    private List<String> overloadWarnings(ProjectAssignment saved) {
        List<ProjectAssignment> mine = assignments.findByUserIdOrderByStartDateAscIdAsc(saved.getUserId());
        TreeSet<LocalDate> bounds = new TreeSet<>();
        for (ProjectAssignment a : mine) {
            bounds.add(a.getStartDate());
            if (a.getEndDate() != null) bounds.add(a.getEndDate().plusDays(1));
        }
        List<String> warnings = new ArrayList<>();
        LocalDate runStart = null;
        int runTotal = 0;
        List<LocalDate> points = new ArrayList<>(bounds);
        for (int i = 0; i < points.size(); i++) {
            LocalDate day = points.get(i);
            LocalDate segmentEnd = i + 1 < points.size() ? points.get(i + 1).minusDays(1) : null;
            int total = 0;
            for (ProjectAssignment a : mine) {
                if (a.overlaps(day, day)) total += a.getAllocation();
            }
            boolean over = total > 100 && saved.overlaps(day, segmentEnd == null ? day : segmentEnd);
            if (runStart != null && (!over || total != runTotal)) {
                warnings.add(overloadText(runStart, day.minusDays(1), runTotal));
                runStart = null;
            }
            if (over && runStart == null) {
                runStart = day;
                runTotal = total;
            }
            if (runStart != null && segmentEnd == null) {
                warnings.add(overloadText(runStart, null, runTotal));
                runStart = null;
            }
        }
        return warnings;
    }

    private static String overloadText(LocalDate start, LocalDate end, int total) {
        return period(start, end) + " 투입률 합계 " + total + "% (100% 초과)";
    }

    // ----- helpers -----

    private void requireUnusedName(String name) {
        if (projects.existsByName(name)) {
            throw conflict("이미 있는 프로젝트 이름입니다: " + name);
        }
    }

    /** Next 프로젝트 번호: start year, type and a 3-digit sequence, e.g. 2027-SM-001. */
    private String nextCode(ProjectType type, LocalDate startDate) {
        String prefix = startDate.getYear() + "-" + type + "-";
        String max = projects.maxCodeWithPrefix(prefix);
        int next = max == null ? 1 : Integer.parseInt(max.substring(prefix.length())) + 1;
        return prefix + String.format("%03d", next);
    }

    private void requireCustomer(Long customerId) {
        if (customerId != null && !customers.existsById(customerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "고객사 " + customerId + "을(를) 찾을 수 없습니다.");
        }
    }

    private static void requireEditable(Project project) {
        if (project.getStatus() == ProjectStatus.COMPLETED) {
            throw conflict("완료된 프로젝트는 고칠 수 없습니다. 먼저 상태를 바꿔 주세요.");
        }
    }

    private static void requirePeriod(LocalDate start, LocalDate end, String what) {
        if (end != null && start.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, what + " 시작일이 종료일보다 늦습니다.");
        }
    }

    /** The type's color that the fewest projects of that type use, so new projects differ from each other. */
    private String autoColor(ProjectType type) {
        return ProjectColors.leastUsed(type, projects.findAll().stream()
                .filter(p -> p.getType() == type).map(Project::getDisplayColor).toList());
    }

    /** True when [start, end] lies inside [outerStart, outerEnd]. */
    private static boolean within(LocalDate start, LocalDate end, LocalDate outerStart, LocalDate outerEnd) {
        if (start.isBefore(outerStart)) return false;
        if (outerEnd == null) return true;
        return end != null && !end.isAfter(outerEnd);
    }

    private static boolean changesMoreThanStatus(ProjectUpdateRequest r) {
        return r.name() != null || r.type() != null || r.startDate() != null || r.endDate() != null
                || r.clearEndDate() != null || r.description() != null || r.customerId() != null
                || r.clearCustomer() != null;
    }

    private static String period(LocalDate start, LocalDate end) {
        return start + " ~ " + (end == null ? "종료일 없음" : end.toString());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
