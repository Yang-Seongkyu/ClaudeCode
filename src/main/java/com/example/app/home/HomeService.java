package com.example.app.home;

import com.example.app.attendance.AttendanceService;
import com.example.app.attendance.AttendanceStatus;
import com.example.app.attendance.AttendanceViews;
import com.example.app.attendance.CorrectionStatus;
import com.example.app.attendance.WorkClock;
import com.example.app.customer.Contract;
import com.example.app.customer.ContractRepository;
import com.example.app.customer.ContractService;
import com.example.app.customer.ContractStatus;
import com.example.app.dashboard.DashboardService;
import com.example.app.dashboard.DashboardViews.EndingAssignment;
import com.example.app.department.Department;
import com.example.app.department.DepartmentRepository;
import com.example.app.home.HomeViews.AdminAlert;
import com.example.app.home.HomeViews.Approvals;
import com.example.app.home.HomeViews.Home;
import com.example.app.home.HomeViews.LeaderAlert;
import com.example.app.home.HomeViews.Me;
import com.example.app.home.HomeViews.MissedCheckOut;
import com.example.app.home.HomeViews.MonthSummary;
import com.example.app.home.HomeViews.PmAlert;
import com.example.app.home.HomeViews.ProjectItem;
import com.example.app.home.HomeViews.Projects;
import com.example.app.home.HomeViews.RoleAlerts;
import com.example.app.home.HomeViews.Waiting;
import com.example.app.project.Project;
import com.example.app.project.ProjectAssignment;
import com.example.app.project.ProjectAssignmentRepository;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectStatus;
import com.example.app.project.ProjectType;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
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
 * Builds the 내 홈 page for one person. Everything shown is the viewer's own data; the role alerts are filled only
 * for a 팀장 (their departments), a current PM (their projects) and an admin. Contract amounts are never shown.
 *
 * <ul>
 *   <li>A pending request is overdue from its 3rd work day after the request day (a Friday request on Wednesday).
 *   <li>Own requests: pending ones always, decided ones for 7 days after the decision.
 *   <li>The 팀장 count of people not in yet starts after 09:00 on a work day.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class HomeService {

    static final int SOON_DAYS = 30;
    static final int OVERDUE_WORKDAYS = 3;
    static final int DECIDED_VISIBLE_DAYS = 7;

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final ProjectRepository projects;
    private final ProjectAssignmentRepository assignments;
    private final ContractRepository contracts;
    private final ContractService contractService;
    private final AttendanceService attendance;
    private final DashboardService dashboard;
    private final WorkClock clock;

    public HomeService(UserRepository users, DepartmentRepository departments, ProjectRepository projects,
            ProjectAssignmentRepository assignments, ContractRepository contracts, ContractService contractService,
            AttendanceService attendance, DashboardService dashboard, WorkClock clock) {
        this.users = users;
        this.departments = departments;
        this.projects = projects;
        this.assignments = assignments;
        this.contracts = contracts;
        this.contractService = contractService;
        this.attendance = attendance;
        this.dashboard = dashboard;
        this.clock = clock;
    }

    public Home home(Long viewerId) {
        User me = users.findById(viewerId).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "직원 " + viewerId + "을(를) 찾을 수 없습니다."));
        LocalDateTime now = clock.now();
        LocalDate today = now.toLocalDate();
        List<User> people = users.findAll();
        List<Department> depts = departments.findAll();
        Map<Long, Project> projectById = projects.findAll().stream()
                .collect(Collectors.toMap(Project::getId, Function.identity()));
        Set<Long> pmProjects = dashboard.pmProjects(viewerId);
        List<Department> led = depts.stream().filter(d -> viewerId.equals(d.getLeaderId())).toList();
        boolean anyAdmin = people.stream().anyMatch(User::isAdmin);

        String deptName = depts.stream().filter(d -> d.getId().equals(me.getDepartmentId()))
                .map(Department::getName).findFirst().orElse(null);
        Me meView = new Me(me.getId(), me.getName(), me.getGrade(), me.getGradeLabel(), me.getJobTitle(),
                me.getDepartmentId(), deptName, me.isAdmin(), led.stream().map(Department::getName).toList(),
                !pmProjects.isEmpty());

        AttendanceViews.Day todayView = attendance.today(viewerId);
        List<AttendanceViews.Correction> mineAll = attendance.listCorrections(null, viewerId, null);

        boolean approver = me.isAdmin() || !led.isEmpty() || !anyAdmin;
        Approvals approvals = approvals(viewerId, approver, today, now, mineAll);
        RoleAlerts roles = new RoleAlerts(
                led.stream().map(d -> leaderAlert(d, people, now)).toList(),
                pmAlerts(viewerId, pmProjects, projectById),
                me.isAdmin() ? adminAlert(today, projectById) : null);

        return new Home(today, now.toLocalTime().truncatedTo(ChronoUnit.SECONDS), meView, todayView,
                missedCheckOut(viewerId, today), projects(viewerId, today, projectById), approvals,
                month(viewerId, today, mineAll), roles);
    }

    private MissedCheckOut missedCheckOut(Long userId, LocalDate today) {
        LocalDate prev = attendance.previousWorkday(today);
        if (prev == null) return null;
        AttendanceViews.Day d = attendance.dayOf(userId, prev);
        if (d.status() != AttendanceStatus.MISSING_CHECK_OUT) return null;
        return new MissedCheckOut(prev, d.pendingCorrection() != null);
    }

    private Projects projects(Long userId, LocalDate today, Map<Long, Project> projectById) {
        List<ProjectItem> current = new ArrayList<>();
        List<ProjectItem> upcoming = new ArrayList<>();
        ProjectItem next = null;
        int total = 0;
        for (ProjectAssignment a : assignments.findByUserIdOrderByStartDateAscIdAsc(userId)) {
            Project p = projectById.get(a.getProjectId());
            if (p == null || a.getEndDate().isBefore(today)) continue;
            ProjectItem item = item(a, p, today);
            if (!a.getStartDate().isAfter(today)) {
                current.add(item);
                total += a.getAllocation();
            } else if (item.daysUntilStart() <= SOON_DAYS) {
                upcoming.add(item);
            } else if (next == null) {
                next = item;
            }
        }
        current.sort(Comparator.comparing(ProjectItem::endDate).thenComparing(ProjectItem::assignmentId));
        return new Projects(total, current, upcoming, current.isEmpty() && upcoming.isEmpty() ? next : null);
    }

    private static ProjectItem item(ProjectAssignment a, Project p, LocalDate today) {
        long left = ChronoUnit.DAYS.between(today, a.getEndDate());
        long untilStart = Math.max(0, ChronoUnit.DAYS.between(today, a.getStartDate()));
        String type = p.isInternal() ? "사내" : p.getType() == ProjectType.SI ? (a.isOnSite() ? "SI 상주" : "SI 비상주") : "SM";
        return new ProjectItem(a.getId(), p.getId(), p.getCode(), p.getName(), type, a.isOnSite(), p.isInternal(),
                p.getStatus().name(), p.getStatusLabel(), a.getRole().name(), a.getAllocation(), a.getStartDate(),
                a.getEndDate(), left, untilStart, left <= SOON_DAYS);
    }

    private Approvals approvals(Long viewerId, boolean approver, LocalDate today, LocalDateTime now,
            List<AttendanceViews.Correction> mineAll) {
        List<Waiting> toDecide = !approver ? List.of() : attendance.decidableBy(viewerId).stream()
                .map(c -> {
                    int days = attendance.workdaysAfter(c.createdAt().toLocalDate(), today);
                    return new Waiting(c, days, days >= OVERDUE_WORKDAYS);
                })
                .toList();
        LocalDateTime decidedSince = now.minusDays(DECIDED_VISIBLE_DAYS);
        List<AttendanceViews.Correction> mine = mineAll.stream()
                .filter(c -> c.status() == CorrectionStatus.REQUESTED
                        || (c.decidedAt() != null && !c.decidedAt().isBefore(decidedSince)))
                .toList();
        int overdue = (int) toDecide.stream().filter(Waiting::overdue).count();
        return new Approvals(approver, toDecide.size(), overdue, toDecide, mine);
    }

    private MonthSummary month(Long userId, LocalDate today, List<AttendanceViews.Correction> mineAll) {
        YearMonth ym = YearMonth.from(today);
        List<AttendanceViews.Day> days = attendance.month(userId, ym.toString()).stream()
                .filter(d -> !d.date().isAfter(today) && d.status() != null).toList();
        Function<Set<AttendanceStatus>, Integer> count = set ->
                (int) days.stream().filter(d -> set.contains(d.status())).count();
        int pending = (int) mineAll.stream().filter(c -> c.status() == CorrectionStatus.REQUESTED).count();
        return new MonthSummary(ym.toString(),
                count.apply(Set.of(AttendanceStatus.NORMAL)),
                count.apply(Set.of(AttendanceStatus.LATE, AttendanceStatus.LATE_EARLY_LEAVE)),
                count.apply(Set.of(AttendanceStatus.EARLY_LEAVE, AttendanceStatus.LATE_EARLY_LEAVE)),
                count.apply(Set.of(AttendanceStatus.ABSENT)),
                count.apply(Set.of(AttendanceStatus.MISSING_CHECK_OUT)),
                count.apply(Set.of(AttendanceStatus.VACATION)),
                count.apply(Set.of(AttendanceStatus.HOLIDAY_WORK)),
                pending);
    }

    private LeaderAlert leaderAlert(Department dept, List<User> people, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        boolean workday = attendance.isWorkday(today);
        boolean started = now.toLocalTime().isAfter(LocalTime.of(9, 0, 59));
        List<User> members = people.stream().filter(u -> dept.getId().equals(u.getDepartmentId())).toList();
        int in = 0;
        int late = 0;
        int vacation = 0;
        int pendingNotIn = 0;
        for (User u : members) {
            AttendanceViews.Day d = attendance.dayOf(u.getId(), today);
            if (d.status() == AttendanceStatus.VACATION) {
                vacation++;
            } else if (d.checkIn() != null) {
                in++;
                if (workday && AttendanceService.isLate(d.checkIn())) late++;
            } else if (d.pendingCorrection() != null) {
                pendingNotIn++;
            }
        }
        Integer notYetIn = workday && started ? members.size() - in - vacation - pendingNotIn : null;
        int undecided = attendance.listCorrections(CorrectionStatus.REQUESTED, null, dept.getId()).size();
        return new LeaderAlert(dept.getId(), dept.getName(), workday, members.size(), in, late, vacation, notYetIn,
                pendingNotIn, undecided);
    }

    private List<PmAlert> pmAlerts(Long userId, Set<Long> pmProjects, Map<Long, Project> projectById) {
        if (pmProjects.isEmpty()) return List.of();
        Map<Long, List<EndingAssignment>> ending = dashboard.endingInPmProjects(userId, SOON_DAYS).stream()
                .collect(Collectors.groupingBy(EndingAssignment::projectId));
        return pmProjects.stream().map(projectById::get).filter(Objects::nonNull)
                .sorted(Comparator.comparing(Project::getCode))
                .map(p -> {
                    List<EndingAssignment> list = ending.getOrDefault(p.getId(), List.of());
                    return new PmAlert(p.getId(), p.getCode(), p.getName(), list.size(),
                            list.stream().anyMatch(EndingAssignment::pmGap));
                })
                .toList();
    }

    /** Same rules as the badges on the projects page ("계약 미입력", "체결 계약 없음"). */
    private AdminAlert adminAlert(LocalDate today, Map<Long, Project> projectById) {
        int expiring = contractService.search(null, SOON_DAYS).size();
        Map<Long, List<Contract>> byProject = contracts.findAll().stream()
                .collect(Collectors.groupingBy(Contract::getProjectId));
        int noContract = 0;
        int noSigned = 0;
        for (Project p : projectById.values()) {
            List<Contract> own = byProject.getOrDefault(p.getId(), List.of());
            if (!p.isInternal() && p.getStatus() != ProjectStatus.COMPLETED && own.isEmpty()) {
                noContract++;
            } else if (p.getStatus() == ProjectStatus.IN_PROGRESS && own.stream().noneMatch(c ->
                    c.getStatus() == ContractStatus.SIGNED
                            && !c.getStartDate().isAfter(today) && !c.getEndDate().isBefore(today))) {
                noSigned++;
            }
        }
        return new AdminAlert(expiring, noSigned, noContract);
    }
}
