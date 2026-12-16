package com.example.app.customer;

import com.example.app.attendance.WorkClock;
import com.example.app.project.Project;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Business logic for contracts (계약). Every save re-checks the rules:
 *
 * <ul>
 *   <li>A contract can be added only to a project that has a customer.
 *   <li>Start and end dates are required and inclusive; start must not be after end.
 *   <li>A SIGNED contract must have an amount (won, VAT excluded, 0 or more).
 *   <li>Contracts of a COMPLETED project are read-only.
 *   <li>A period outside the project period, or a signed contract overlapping another signed contract of
 *       the same project, is allowed but returned as a warning.
 * </ul>
 */
@Service
@Transactional
public class ContractService {

    private final ContractRepository contracts;
    private final ProjectRepository projects;
    private final CustomerRepository customers;
    private final WorkClock clock;

    public ContractService(ContractRepository contracts, ProjectRepository projects, CustomerRepository customers,
            WorkClock clock) {
        this.contracts = contracts;
        this.projects = projects;
        this.customers = customers;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ContractResponse> ofProject(Long projectId) {
        Project project = findProject(projectId);
        return contracts.findByProjectIdOrderByStartDateAscIdAsc(projectId).stream()
                .map(c -> toResponse(c, project, List.of())).toList();
    }

    /**
     * Contracts, optionally only those of one customer's projects, and optionally only signed contracts
     * that end within the next expiringWithinDays days (today included).
     */
    @Transactional(readOnly = true)
    public List<ContractResponse> search(Long customerId, Integer expiringWithinDays) {
        List<Project> scope = customerId == null ? projects.findAll() : projects.findByCustomerId(customerId);
        Map<Long, Project> byId = scope.stream().collect(Collectors.toMap(Project::getId, Function.identity()));
        List<Contract> found = customerId == null ? contracts.findAll()
                : contracts.findByProjectIdInOrderByStartDateAscIdAsc(List.copyOf(byId.keySet()));
        if (expiringWithinDays != null) {
            if (expiringWithinDays < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "expiringWithinDays는 0 이상이어야 합니다.");
            }
            LocalDate today = clock.today();
            LocalDate limit = today.plusDays(expiringWithinDays);
            found = found.stream()
                    .filter(c -> c.getStatus() == ContractStatus.SIGNED)
                    .filter(c -> !c.getEndDate().isBefore(today) && !c.getEndDate().isAfter(limit))
                    .toList();
        }
        Comparator<Contract> order = expiringWithinDays != null
                ? Comparator.comparing(Contract::getEndDate).thenComparing(Contract::getId)
                : Comparator.comparing(Contract::getStartDate).thenComparing(Contract::getId);
        return found.stream().sorted(order)
                .map(c -> toResponse(c, byId.get(c.getProjectId()), List.of())).toList();
    }

    @Transactional(readOnly = true)
    public ContractResponse get(Long id) {
        Contract c = findContract(id);
        return toResponse(c, findProject(c.getProjectId()), List.of());
    }

    public ContractResponse create(Long projectId, ContractRequest request) {
        Project project = findProject(projectId);
        requireEditable(project);
        if (project.getCustomerId() == null) {
            throw conflict("고객사가 정해진 프로젝트에만 계약을 추가할 수 있습니다. 먼저 프로젝트의 고객사를 골라 주세요.");
        }
        if (request.name() == null) throw badRequest("계약명을 입력해 주세요.");
        if (request.startDate() == null) throw badRequest("계약 시작일을 입력해 주세요.");
        if (request.endDate() == null) throw badRequest("계약 종료일을 입력해 주세요.");
        ContractStatus status = request.status() == null ? ContractStatus.NEGOTIATING : request.status();
        Long amount = Boolean.TRUE.equals(request.clearAmount()) ? null : request.amount();
        check(status, amount, request.startDate(), request.endDate());
        Contract saved = contracts.save(new Contract(projectId, request.name().trim(),
                request.kind() == null ? ContractKind.INITIAL : request.kind(), status,
                Boolean.TRUE.equals(request.clearSignedDate()) ? null : request.signedDate(),
                request.startDate(), request.endDate(), amount, blankToNull(request.memo())));
        return toResponse(saved, project, warnings(saved, project));
    }

    public ContractResponse update(Long id, ContractRequest request) {
        Contract c = findContract(id);
        Project project = findProject(c.getProjectId());
        requireEditable(project);
        ContractStatus status = request.status() != null ? request.status() : c.getStatus();
        Long amount = Boolean.TRUE.equals(request.clearAmount()) ? null
                : request.amount() != null ? request.amount() : c.getAmount();
        LocalDate start = request.startDate() != null ? request.startDate() : c.getStartDate();
        LocalDate end = request.endDate() != null ? request.endDate() : c.getEndDate();
        check(status, amount, start, end);
        if (request.name() != null) c.setName(request.name().trim());
        if (request.kind() != null) c.setKind(request.kind());
        c.setStatus(status);
        c.setAmount(amount);
        if (Boolean.TRUE.equals(request.clearSignedDate())) c.setSignedDate(null);
        else if (request.signedDate() != null) c.setSignedDate(request.signedDate());
        c.setStartDate(start);
        c.setEndDate(end);
        if (request.memo() != null) c.setMemo(blankToNull(request.memo()));
        return toResponse(c, project, warnings(c, project));
    }

    public void delete(Long id) {
        Contract c = findContract(id);
        requireEditable(findProject(c.getProjectId()));
        contracts.delete(c);
    }

    // ----- helpers -----

    private static void check(ContractStatus status, Long amount, LocalDate start, LocalDate end) {
        if (start.isAfter(end)) throw badRequest("계약 시작일이 종료일보다 늦습니다.");
        if (status == ContractStatus.SIGNED && amount == null) {
            throw badRequest("체결된 계약은 금액을 입력해 주세요.");
        }
    }

    private List<String> warnings(Contract saved, Project project) {
        List<String> warnings = new ArrayList<>();
        boolean beforeProject = saved.getStartDate().isBefore(project.getStartDate());
        boolean afterProject = project.getEndDate() != null && saved.getEndDate().isAfter(project.getEndDate());
        if (beforeProject || afterProject) {
            warnings.add("계약 기간이 프로젝트 기간(" + period(project.getStartDate(), project.getEndDate())
                    + ")을 벗어납니다.");
        }
        if (saved.getStatus() == ContractStatus.SIGNED) {
            for (Contract other : contracts.findByProjectIdOrderByStartDateAscIdAsc(project.getId())) {
                if (other.getId().equals(saved.getId()) || other.getStatus() != ContractStatus.SIGNED) continue;
                if (other.overlaps(saved.getStartDate(), saved.getEndDate())) {
                    warnings.add("체결된 계약 '" + other.getName() + "'("
                            + period(other.getStartDate(), other.getEndDate()) + ")과 기간이 겹칩니다.");
                }
            }
        }
        return warnings;
    }

    private ContractResponse toResponse(Contract c, Project project, List<String> warnings) {
        Long customerId = project == null ? null : project.getCustomerId();
        String customerName = customerId == null ? null
                : customers.findById(customerId).map(Customer::getName).orElse(null);
        return new ContractResponse(c.getId(), c.getProjectId(), project == null ? null : project.getName(),
                customerId, customerName, c.getName(), c.getKind(), c.getKind().label(), c.getStatus(),
                c.getStatus().label(), c.getSignedDate(), c.getStartDate(), c.getEndDate(), c.getAmount(),
                c.getMemo(), c.getCreatedAt(), warnings);
    }

    private Project findProject(Long id) {
        return projects.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "프로젝트 " + id + "을(를) 찾을 수 없습니다."));
    }

    private Contract findContract(Long id) {
        return contracts.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "계약 " + id + "을(를) 찾을 수 없습니다."));
    }

    private static void requireEditable(Project project) {
        if (project.getStatus() == ProjectStatus.COMPLETED) {
            throw conflict("완료된 프로젝트의 계약은 고칠 수 없습니다. 먼저 프로젝트 상태를 바꿔 주세요.");
        }
    }

    private static String period(LocalDate start, LocalDate end) {
        return start + " ~ " + (end == null ? "종료일 없음" : end.toString());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
