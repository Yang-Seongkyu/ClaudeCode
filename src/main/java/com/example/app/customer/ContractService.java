package com.example.app.customer;

import com.example.app.attendance.WorkClock;
import com.example.app.project.Project;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectStatus;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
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
 *   <li>A SIGNED contract must have an amount (won, VAT excluded, 0 or more). A TERMINATED one must have
 *       a terminated date on or after its start.
 *   <li>A CHANGE contract points to a non-CHANGE contract of the same project and holds the total after the
 *       change: the latest signed change (highest id) replaces its parent's amount, and the others are
 *       "superseded" so totals leave them out. Other kinds have no parent.
 *   <li>Only NEGOTIATING contracts that no change points to can be deleted; signed ones are terminated. A
 *       project's last contract can't be deleted. A 사내 (internal) project has no customer and only 0원 contracts.
 *   <li>On a COMPLETED project only 하자보수 (WARRANTY) contracts can be added or edited, and any contract
 *       can still be terminated.
 *   <li>A period outside the project period, or a signed contract overlapping another current signed
 *       contract of the same project (other than its own change chain), is allowed but returned as a warning.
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
        List<Contract> list = contracts.findByProjectIdOrderByStartDateAscIdAsc(projectId);
        Set<Long> superseded = superseded(list);
        return list.stream().map(c -> toResponse(c, project, superseded, List.of())).toList();
    }

    /**
     * Contracts, optionally only those of one customer's projects, and optionally only current signed
     * contracts (not superseded) that end within the next expiringWithinDays days (today included).
     */
    @Transactional(readOnly = true)
    public List<ContractResponse> search(Long customerId, Integer expiringWithinDays) {
        if (expiringWithinDays != null && expiringWithinDays < 0) {
            throw badRequest("expiringWithinDays는 0 이상이어야 합니다.");
        }
        List<Project> scope = customerId == null ? projects.findAll() : projects.findByCustomerId(customerId);
        Map<Long, Project> byId = scope.stream().collect(Collectors.toMap(Project::getId, Function.identity()));
        List<Contract> found = customerId == null ? contracts.findAll()
                : contracts.findByProjectIdInOrderByStartDateAscIdAsc(List.copyOf(byId.keySet()));
        Set<Long> superseded = new HashSet<>();
        found.stream().collect(Collectors.groupingBy(Contract::getProjectId))
                .values().forEach(group -> superseded.addAll(superseded(group)));
        if (expiringWithinDays != null) {
            LocalDate today = clock.today();
            LocalDate limit = today.plusDays(expiringWithinDays);
            found = found.stream()
                    .filter(c -> c.getStatus() == ContractStatus.SIGNED && !superseded.contains(c.getId()))
                    .filter(c -> !c.getEndDate().isBefore(today) && !c.getEndDate().isAfter(limit))
                    .toList();
        }
        Comparator<Contract> order = expiringWithinDays != null
                ? Comparator.comparing(Contract::getEndDate).thenComparing(Contract::getId)
                : Comparator.comparing(Contract::getStartDate).thenComparing(Contract::getId);
        return found.stream().sorted(order)
                .map(c -> toResponse(c, byId.get(c.getProjectId()), superseded, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public ContractResponse get(Long id) {
        Contract c = findContract(id);
        return respond(c, findProject(c.getProjectId()), List.of());
    }

    public ContractResponse create(Long projectId, ContractRequest request) {
        Project project = findProject(projectId);
        ContractKind kind = request.kind() == null ? ContractKind.INITIAL : request.kind();
        if (project.getStatus() == ProjectStatus.COMPLETED && kind != ContractKind.WARRANTY) {
            throw conflict("완료된 프로젝트에는 하자보수 계약만 추가할 수 있습니다.");
        }
        if (!project.isInternal() && project.getCustomerId() == null) {
            throw conflict("고객사가 정해진 프로젝트에만 계약을 추가할 수 있습니다. 먼저 프로젝트의 고객사를 골라 주세요.");
        }
        if (request.name() == null) throw badRequest("계약명을 입력해 주세요.");
        if (request.startDate() == null) throw badRequest("계약 시작일을 입력해 주세요.");
        if (request.endDate() == null) throw badRequest("계약 종료일을 입력해 주세요.");
        ContractStatus status = request.status() == null ? ContractStatus.NEGOTIATING : request.status();
        Long amount = Boolean.TRUE.equals(request.clearAmount()) ? null : request.amount();
        LocalDate terminated = status == ContractStatus.TERMINATED ? request.terminatedDate() : null;
        check(status, amount, request.startDate(), request.endDate(), terminated);
        requireZeroIfInternal(project, amount);
        Long parentId = checkParent(projectId, null, kind, request.parentContractId());
        Contract saved = contracts.save(new Contract(projectId, request.name().trim(), kind, status,
                Boolean.TRUE.equals(request.clearSignedDate()) ? null : request.signedDate(),
                request.startDate(), request.endDate(), amount, blankToNull(request.memo())));
        saved.setParentContractId(parentId);
        saved.setTerminatedDate(terminated);
        return respond(saved, project, warnings(saved, project));
    }

    public ContractResponse update(Long id, ContractRequest request) {
        Contract c = findContract(id);
        Project project = findProject(c.getProjectId());
        ContractKind kind = request.kind() != null ? request.kind() : c.getKind();
        ContractStatus status = request.status() != null ? request.status() : c.getStatus();
        if (project.getStatus() == ProjectStatus.COMPLETED && !(c.getKind() == ContractKind.WARRANTY
                && kind == ContractKind.WARRANTY) && !onlyTerminates(request)) {
            throw conflict("완료된 프로젝트의 계약은 해지만 할 수 있습니다 (하자보수 계약은 수정 가능). "
                    + "다른 수정은 먼저 프로젝트 상태를 바꿔 주세요.");
        }
        Long amount = Boolean.TRUE.equals(request.clearAmount()) ? null
                : request.amount() != null ? request.amount() : c.getAmount();
        LocalDate start = request.startDate() != null ? request.startDate() : c.getStartDate();
        LocalDate end = request.endDate() != null ? request.endDate() : c.getEndDate();
        LocalDate terminated = status != ContractStatus.TERMINATED ? null
                : request.terminatedDate() != null ? request.terminatedDate() : c.getTerminatedDate();
        check(status, amount, start, end, terminated);
        requireZeroIfInternal(project, amount);
        Long parentId = checkParent(c.getProjectId(), id, kind,
                request.parentContractId() != null ? request.parentContractId()
                        : kind == ContractKind.CHANGE ? c.getParentContractId() : null);
        if (kind == ContractKind.CHANGE && contracts.existsByParentContractId(id)) {
            throw conflict("변경 계약이 연결된 계약은 변경 계약으로 바꿀 수 없습니다.");
        }
        if (request.name() != null) c.setName(request.name().trim());
        c.setKind(kind);
        c.setParentContractId(parentId);
        c.setStatus(status);
        c.setTerminatedDate(terminated);
        c.setAmount(amount);
        if (Boolean.TRUE.equals(request.clearSignedDate())) c.setSignedDate(null);
        else if (request.signedDate() != null) c.setSignedDate(request.signedDate());
        c.setStartDate(start);
        c.setEndDate(end);
        if (request.memo() != null) c.setMemo(blankToNull(request.memo()));
        return respond(c, project, warnings(c, project));
    }

    public void delete(Long id) {
        Contract c = findContract(id);
        Project project = findProject(c.getProjectId());
        if (c.getStatus() != ContractStatus.NEGOTIATING) {
            throw conflict("협의 중인 계약만 삭제할 수 있습니다. 체결된 계약은 해지로 처리해 주세요.");
        }
        if (project.getStatus() == ProjectStatus.COMPLETED && c.getKind() != ContractKind.WARRANTY) {
            throw conflict("완료된 프로젝트의 계약은 삭제할 수 없습니다.");
        }
        if (contracts.existsByParentContractId(id)) {
            throw conflict("변경 계약이 연결된 계약은 삭제할 수 없습니다. 먼저 변경 계약을 지워 주세요.");
        }
        if (contracts.findByProjectIdOrderByStartDateAscIdAsc(project.getId()).size() == 1) {
            throw conflict("프로젝트의 마지막 계약은 삭제할 수 없습니다. 고쳐서 쓰거나 다른 계약을 먼저 넣어 주세요.");
        }
        contracts.delete(c);
    }

    // ----- helpers -----

    private static void check(ContractStatus status, Long amount, LocalDate start, LocalDate end,
            LocalDate terminated) {
        if (start.isAfter(end)) throw badRequest("계약 시작일이 종료일보다 늦습니다.");
        if (status == ContractStatus.SIGNED && amount == null) {
            throw badRequest("체결된 계약은 금액을 입력해 주세요.");
        }
        if (status == ContractStatus.TERMINATED) {
            if (terminated == null) throw badRequest("해지한 계약은 해지일을 입력해 주세요.");
            if (terminated.isBefore(start)) throw badRequest("해지일이 계약 시작일보다 빠릅니다.");
        }
    }

    private static void requireZeroIfInternal(Project project, Long amount) {
        if (project.isInternal() && amount != null && amount != 0) {
            throw badRequest("사내 프로젝트의 계약은 0원입니다.");
        }
    }

    /** Checks the parent link for the given kind and returns the parent id to store. */
    private Long checkParent(Long projectId, Long selfId, ContractKind kind, Long parentId) {
        if (kind != ContractKind.CHANGE) {
            if (parentId != null) throw badRequest("원계약은 변경 계약에만 지정할 수 있습니다.");
            return null;
        }
        if (parentId == null) throw badRequest("변경 계약은 어느 계약을 바꾸는지 원계약을 골라 주세요.");
        Contract parent = contracts.findById(parentId)
                .orElseThrow(() -> badRequest("원계약 " + parentId + "을(를) 찾을 수 없습니다."));
        if (parent.getId().equals(selfId) || !parent.getProjectId().equals(projectId)
                || parent.getKind() == ContractKind.CHANGE) {
            throw badRequest("원계약은 같은 프로젝트의 최초·하자보수 계약이어야 합니다.");
        }
        return parentId;
    }

    /** True when the request only terminates the contract (status, terminated date, memo). */
    private static boolean onlyTerminates(ContractRequest r) {
        return r.status() == ContractStatus.TERMINATED && r.name() == null && r.kind() == null
                && r.signedDate() == null && r.startDate() == null && r.endDate() == null && r.amount() == null
                && r.parentContractId() == null && r.clearAmount() == null && r.clearSignedDate() == null;
    }

    /**
     * Ids of contracts whose amount no longer counts: a parent with a signed change, and every signed change
     * but the latest (highest id) of the same parent.
     */
    static Set<Long> superseded(List<Contract> ofOneProject) {
        Map<Long, Long> latestChange = new HashMap<>();
        for (Contract c : ofOneProject) {
            if (c.getKind() == ContractKind.CHANGE && c.getStatus() == ContractStatus.SIGNED) {
                latestChange.merge(c.getParentContractId(), c.getId(), Math::max);
            }
        }
        Set<Long> result = new HashSet<>(latestChange.keySet());
        for (Contract c : ofOneProject) {
            if (c.getKind() == ContractKind.CHANGE && c.getStatus() == ContractStatus.SIGNED
                    && !c.getId().equals(latestChange.get(c.getParentContractId()))) {
                result.add(c.getId());
            }
        }
        return result;
    }

    private List<String> warnings(Contract saved, Project project) {
        List<String> warnings = new ArrayList<>();
        boolean beforeProject = saved.getStartDate().isBefore(project.getStartDate());
        // 하자보수 runs after the project by nature, so only its start is checked.
        boolean afterProject = saved.getKind() != ContractKind.WARRANTY && project.getEndDate() != null
                && saved.getEndDate().isAfter(project.getEndDate());
        if (beforeProject || afterProject) {
            warnings.add("계약 기간이 프로젝트 기간(" + period(project.getStartDate(), project.getEndDate())
                    + ")을 벗어납니다.");
        }
        if (saved.getStatus() == ContractStatus.SIGNED) {
            List<Contract> all = contracts.findByProjectIdOrderByStartDateAscIdAsc(project.getId());
            Set<Long> superseded = superseded(all);
            for (Contract other : all) {
                if (other.getId().equals(saved.getId()) || other.getStatus() != ContractStatus.SIGNED
                        || superseded.contains(other.getId()) || sameChain(saved, other)) {
                    continue;
                }
                if (other.overlaps(saved.getStartDate(), saved.getEndDate())) {
                    warnings.add("체결된 계약 '" + other.getName() + "'("
                            + period(other.getStartDate(), other.getEndDate()) + ")과 기간이 겹칩니다.");
                }
            }
        }
        return warnings;
    }

    /** True when one contract changes the other, or both change the same contract. */
    private static boolean sameChain(Contract a, Contract b) {
        Long rootA = a.getParentContractId() != null ? a.getParentContractId() : a.getId();
        Long rootB = b.getParentContractId() != null ? b.getParentContractId() : b.getId();
        return Objects.equals(rootA, rootB);
    }

    private ContractResponse respond(Contract c, Project project, List<String> warnings) {
        Set<Long> superseded = superseded(contracts.findByProjectIdOrderByStartDateAscIdAsc(project.getId()));
        return toResponse(c, project, superseded, warnings);
    }

    private ContractResponse toResponse(Contract c, Project project, Set<Long> superseded, List<String> warnings) {
        Long customerId = project == null ? null : project.getCustomerId();
        String customerName = customerId == null ? null
                : customers.findById(customerId).map(Customer::getName).orElse(null);
        return new ContractResponse(c.getId(), c.getProjectId(), project == null ? null : project.getName(),
                customerId, customerName, c.getName(), c.getKind(), c.getKind().label(), c.getStatus(),
                c.getStatus().label(), c.getSignedDate(), c.getStartDate(), c.getEndDate(), c.getAmount(),
                c.getParentContractId(), c.getTerminatedDate(), superseded.contains(c.getId()), c.getMemo(),
                c.getCreatedAt(), warnings);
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
