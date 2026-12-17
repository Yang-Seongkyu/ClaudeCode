package com.example.app.dashboard;

import com.example.app.attendance.Holiday;
import com.example.app.attendance.HolidayRepository;
import com.example.app.attendance.WorkClock;
import com.example.app.dashboard.DashboardViews.AllocationTable;
import com.example.app.dashboard.DashboardViews.AssignmentBrief;
import com.example.app.dashboard.DashboardViews.Availability;
import com.example.app.dashboard.DashboardViews.Candidate;
import com.example.app.dashboard.DashboardViews.EndingAssignment;
import com.example.app.dashboard.DashboardViews.EndingList;
import com.example.app.dashboard.DashboardViews.MonthCell;
import com.example.app.dashboard.DashboardViews.MySchedule;
import com.example.app.dashboard.DashboardViews.NextAssignment;
import com.example.app.dashboard.DashboardViews.PersonRow;
import com.example.app.dashboard.DashboardViews.ProjectList;
import com.example.app.dashboard.DashboardViews.ProjectRow;
import com.example.app.dashboard.DashboardViews.Summary;
import com.example.app.dashboard.DashboardViews.Timeline;
import com.example.app.dashboard.DashboardViews.TimelineBar;
import com.example.app.dashboard.DashboardViews.TimelineProject;
import com.example.app.dashboard.DashboardViews.TimelineRow;
import com.example.app.dashboard.DashboardViews.Viewer;
import com.example.app.department.Department;
import com.example.app.department.DepartmentRepository;
import com.example.app.project.AssignmentRole;
import com.example.app.project.Project;
import com.example.app.project.ProjectAssignment;
import com.example.app.project.ProjectAssignmentRepository;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectStatus;
import com.example.app.project.ProjectType;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Read-only numbers for the 투입 현황 dashboard, computed from assignments, projects, users and holidays.
 *
 * <ul>
 *   <li>일 투입률: the sum of the allocations of a person's assignments covering that day (both ends inclusive),
 *       whatever the project's status.
 *   <li>Business days are weekdays that are not in the holidays table. 월 투입률 is the average 일 투입률 over
 *       the month's business days; the peak is the highest of those days.
 *   <li>Only admins, 팀장 (department leaders) and current PMs may look (403 otherwise); while no admin exists
 *       everyone may, as on the other pages. A current PM is the PM of a planned or in-progress project whose PM
 *       assignment has not ended yet. "My schedule" is open to the person themself.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    static final int DEFAULT_MONTHS = 6;
    static final int ENDING_SOON_DAYS = 30;
    static final int TIMELINE_MONTHS = 12;
    static final int TIMELINE_MONTHS_BEFORE = 5; // default: this month is the 6th column
    private static final int MAX_MONTHS = 24;
    private static final int MAX_SEARCH_DAYS = 366;

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final ProjectRepository projects;
    private final ProjectAssignmentRepository assignments;
    private final HolidayRepository holidays;
    private final WorkClock clock;

    public DashboardService(UserRepository users, DepartmentRepository departments, ProjectRepository projects,
            ProjectAssignmentRepository assignments, HolidayRepository holidays, WorkClock clock) {
        this.users = users;
        this.departments = departments;
        this.projects = projects;
        this.assignments = assignments;
        this.holidays = holidays;
        this.clock = clock;
    }

    // ----- endpoints -----

    public Summary summary(Long viewerId) {
        Data d = load();
        Viewer viewer = requireViewer(d, viewerId);
        LocalDate today = d.today;
        YearMonth month = YearMonth.from(today);
        int si = 0, sm = 0, internal = 0;
        for (Project p : d.projects.values()) {
            if (p.getStatus() != ProjectStatus.IN_PROGRESS) continue;
            if (p.isInternal()) internal++;
            else if (p.getType() == ProjectType.SI) si++;
            else sm++;
        }
        List<LocalDate> days = d.businessDays(month.atDay(1), month.atEndOfMonth());
        int idle = 0, overloaded = 0, averageSum = 0, averageCount = 0;
        for (User u : d.users) {
            List<ProjectAssignment> mine = d.byUser(u.getId());
            if (dayTotal(mine, today) == 0) idle++;
            if (!days.isEmpty()) {
                int[] avgPeak = averageAndPeak(mine, days);
                averageSum += avgPeak[0];
                averageCount++;
                if (avgPeak[1] > 100) overloaded++;
            }
        }
        List<EndingAssignment> ending = endingAssignments(d, viewer, ENDING_SOON_DAYS);
        int withoutNext = (int) ending.stream().filter(EndingAssignment::noNext).count();
        Integer average = averageCount == 0 ? null : Math.round((float) averageSum / averageCount);
        return new Summary(today, month.toString(), si, sm, internal, average, idle, ending.size(), withoutNext,
                overloaded, viewer);
    }

    public AllocationTable allocations(Long viewerId, YearMonth from, Integer months, Long departmentId) {
        Data d = load();
        requireViewer(d, viewerId);
        List<YearMonth> range = monthRange(d.today, from, months);
        List<PersonRow> rows = new ArrayList<>();
        for (User u : d.sortedUsers()) {
            if (departmentId != null && !departmentId.equals(u.getDepartmentId())) continue;
            List<ProjectAssignment> mine = d.byUser(u.getId());
            rows.add(new PersonRow(u.getId(), u.getName(), u.getGrade(), u.getGradeLabel(), u.getDepartmentId(),
                    d.departmentName(u.getDepartmentId()), dayTotal(mine, d.today), monthCells(d, mine, range)));
        }
        return new AllocationTable(d.today, range.stream().map(YearMonth::toString).toList(), rows);
    }

    public Timeline timeline(Long viewerId, YearMonth from, Long projectId) {
        Data d = load();
        requireViewer(d, viewerId);
        YearMonth start = from == null ? YearMonth.from(d.today).minusMonths(TIMELINE_MONTHS_BEFORE) : from;
        if (start.getYear() < 2000 || start.getYear() > 2100) {
            throw badRequest("시작 월은 2000년에서 2100년 사이로 골라 주세요.");
        }
        if (projectId != null && !d.projects.containsKey(projectId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "프로젝트를 찾을 수 없어요.");
        }
        List<YearMonth> range = new ArrayList<>();
        for (int i = 0; i < TIMELINE_MONTHS; i++) range.add(start.plusMonths(i));
        LocalDate first = start.atDay(1);
        LocalDate last = range.get(range.size() - 1).atEndOfMonth();
        List<ProjectAssignment> inYear = d.all.stream()
                .filter(a -> !a.getStartDate().isAfter(last) && !a.getEndDate().isBefore(first)).toList();

        Set<Long> projectIds = inYear.stream().map(ProjectAssignment::getProjectId).collect(Collectors.toSet());
        List<Project> shown = d.projects.values().stream().filter(p -> projectIds.contains(p.getId()))
                .sorted(Comparator.comparing(Project::getStartDate).thenComparing(Project::getCode)).toList();
        List<TimelineProject> projectViews = new ArrayList<>();
        for (int i = 0; i < shown.size(); i++) {
            Project p = shown.get(i);
            projectViews.add(new TimelineProject(p.getId(), p.getCode(), p.getName(), p.getType().name(),
                    p.isInternal(), p.getStatus().name(), p.getStartDate(), p.getEndDate(), i));
        }

        Map<Long, List<ProjectAssignment>> byUser = inYear.stream()
                .filter(a -> projectId == null || projectId.equals(a.getProjectId()))
                .collect(Collectors.groupingBy(ProjectAssignment::getUserId));
        List<TimelineRow> rows = new ArrayList<>();
        for (User u : d.sortedUsers()) {
            List<ProjectAssignment> mine = byUser.get(u.getId());
            if (mine == null) continue;
            List<TimelineBar> bars = mine.stream()
                    .sorted(Comparator.comparing(ProjectAssignment::getStartDate)
                            .thenComparing(ProjectAssignment::getId))
                    .map(a -> new TimelineBar(a.getId(), a.getProjectId(), a.getRole().name(), a.isOnSite(),
                            a.getAllocation(), a.getStartDate(), a.getEndDate(), a.getStartDate().isBefore(first),
                            a.getEndDate().isAfter(last)))
                    .toList();
            rows.add(new TimelineRow("EMPLOYEE", u.getId(), u.getName(), u.getGrade(), u.getGradeLabel(),
                    u.getDepartmentId(), d.departmentName(u.getDepartmentId()), bars));
        }
        if (projectId != null) {
            // One project: earliest 투입일 first, like a Gantt chart.
            rows.sort(Comparator.comparing((TimelineRow r) -> r.bars().get(0).startDate())
                    .thenComparing(TimelineRow::name));
        }
        return new Timeline(d.today, range.stream().map(YearMonth::toString).toList(), projectId, projectViews,
                rows);
    }

    public EndingList ending(Long viewerId, Integer withinDays) {
        Data d = load();
        Viewer viewer = requireViewer(d, viewerId);
        int within = withinDays == null ? ENDING_SOON_DAYS : withinDays;
        if (within < 0 || within > MAX_SEARCH_DAYS) {
            throw badRequest("기간은 0일에서 " + MAX_SEARCH_DAYS + "일 사이로 골라 주세요.");
        }
        return new EndingList(d.today, within, endingAssignments(d, viewer, within));
    }

    public Availability availability(Long viewerId, LocalDate start, LocalDate end, Integer allocation,
            Boolean onSite, Long departmentId, String grade) {
        Data d = load();
        requireViewer(d, viewerId);
        if (start == null || end == null) throw badRequest("시작일과 종료일을 넣어 주세요.");
        if (start.isAfter(end)) throw badRequest("종료일이 시작일보다 빠릅니다.");
        if (ChronoUnit.DAYS.between(start, end) >= MAX_SEARCH_DAYS) throw badRequest("기간은 1년까지 찾을 수 있습니다.");
        int need = allocation == null ? 100 : allocation;
        if (need < 1 || need > 100) throw badRequest("필요 투입률은 1에서 100 사이로 넣어 주세요.");
        boolean site = Boolean.TRUE.equals(onSite);
        List<LocalDate> days = d.businessDays(start, end);
        if (days.isEmpty()) throw badRequest("이 기간에는 영업일이 없습니다.");

        List<Candidate> candidates = new ArrayList<>();
        for (User u : d.sortedUsers()) {
            if (departmentId != null && !departmentId.equals(u.getDepartmentId())) continue;
            if (grade != null && !grade.isBlank() && !grade.equals(u.getGrade())) continue;
            List<ProjectAssignment> overlapping = d.byUser(u.getId()).stream()
                    .filter(a -> a.overlaps(start, end)).toList();
            if (site && !overlapping.isEmpty()) continue;
            int[] avgPeak = averageAndPeak(overlapping, days);
            int maxFree = Math.max(0, 100 - avgPeak[1]);
            int averageFree = Math.max(0, 100 - avgPeak[0]);
            if (averageFree < need) continue;
            LocalDate freeFrom = overlapping.stream().map(ProjectAssignment::getEndDate)
                    .max(Comparator.naturalOrder()).map(e -> e.plusDays(1)).orElse(null);
            candidates.add(new Candidate(u.getId(), u.getName(), u.getGrade(), u.getGradeLabel(),
                    d.departmentName(u.getDepartmentId()), avgPeak[1], maxFree, averageFree, maxFree < need,
                    freeFrom, overlapping.stream().map(d::brief).toList()));
        }
        candidates.sort(Comparator.comparingInt(Candidate::maxFree).reversed()
                .thenComparing(Comparator.comparingInt(Candidate::averageFree).reversed())
                .thenComparing(Candidate::name));
        return new Availability(start, end, need, site, start.isBefore(d.today), days.size(), candidates);
    }

    public ProjectList projectList(Long viewerId) {
        Data d = load();
        requireViewer(d, viewerId);
        LocalDate today = d.today;
        List<ProjectRow> rows = new ArrayList<>();
        for (Project p : d.projects.values()) {
            if (p.getStatus() == ProjectStatus.COMPLETED) continue;
            List<ProjectAssignment> team = d.byProject(p.getId());
            List<ProjectAssignment> now = team.stream().filter(a -> a.overlaps(today, today)).toList();
            ProjectAssignment pm = now.stream().filter(a -> a.getRole() == AssignmentRole.PM).findFirst().orElse(null);
            int progress;
            String note = null;
            if (today.isBefore(p.getStartDate())) {
                progress = 0;
                note = "시작 전";
            } else if (today.isAfter(p.getEndDate())) {
                progress = 100;
                if (p.getStatus() == ProjectStatus.IN_PROGRESS) note = "종료일 지남";
            } else {
                long total = ChronoUnit.DAYS.between(p.getStartDate(), p.getEndDate()) + 1;
                long passed = ChronoUnit.DAYS.between(p.getStartDate(), today) + 1;
                progress = (int) Math.round(100.0 * passed / total);
            }
            double mm = 0;
            for (ProjectAssignment a : team) mm += manMonths(d, a);
            boolean endingSoon = !p.getEndDate().isBefore(today)
                    && !p.getEndDate().isAfter(today.plusDays(ENDING_SOON_DAYS));
            rows.add(new ProjectRow(p.getId(), p.getCode(), p.getName(), p.getType().name(), p.isInternal(),
                    p.getStatus().name(), p.getStatusLabel(), p.getStartDate(), p.getEndDate(), progress, note,
                    (int) now.stream().map(ProjectAssignment::getUserId).distinct().count(),
                    pm == null ? null : pm.getUserId(), pm == null ? null : d.userName(pm.getUserId()),
                    Math.round(mm * 100) / 100.0, team.stream().anyMatch(ProjectAssignment::isOnSite), pm == null,
                    now.isEmpty(), endingSoon));
        }
        rows.sort(Comparator.comparing((ProjectRow r) -> statusOrder(r.status())).thenComparing(ProjectRow::code,
                Comparator.nullsLast(Comparator.naturalOrder())));
        return new ProjectList(today, rows);
    }

    public MySchedule mySchedule(Long userId, YearMonth from, Integer months) {
        if (userId == null) throw badRequest("직원을 골라 주세요.");
        Data d = load();
        User u = d.user(userId);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "직원 " + userId + "을(를) 찾을 수 없습니다.");
        List<YearMonth> range = monthRange(d.today, from, months);
        return new MySchedule(userId, u.getName(), d.today, monthCells(d, d.byUser(userId), range));
    }

    /** For the 내 홈 page: assignments ending within days on projects where userId is currently PM. */
    public List<EndingAssignment> endingInPmProjects(Long userId, int within) {
        Data d = load();
        if (d.user(userId) == null) throw badRequest("직원 " + userId + "을(를) 찾을 수 없습니다.");
        return endingAssignments(d, new Viewer(userId, "PM"), within);
    }

    /** For the 내 홈 page: planned or in-progress projects where userId is PM on an assignment not ended yet. */
    public Set<Long> pmProjects(Long userId) {
        return currentPmProjects(load(), userId);
    }

    // ----- rules -----

    private Viewer requireViewer(Data d, Long viewerId) {
        boolean anyAdmin = d.users.stream().anyMatch(User::isAdmin);
        if (viewerId == null) {
            if (!anyAdmin) return new Viewer(null, "ADMIN");
            throw forbidden("현재 사용자를 골라 주세요. 투입 현황은 관리자·팀장·PM만 볼 수 있습니다.");
        }
        User viewer = d.user(viewerId);
        if (viewer == null) throw badRequest("직원 " + viewerId + "을(를) 찾을 수 없습니다.");
        if (viewer.isAdmin() || !anyAdmin) return new Viewer(viewerId, "ADMIN");
        boolean leader = d.departments.stream().anyMatch(dep -> viewerId.equals(dep.getLeaderId()));
        if (leader) return new Viewer(viewerId, "LEADER");
        if (!currentPmProjects(d, viewerId).isEmpty()) return new Viewer(viewerId, "PM");
        throw forbidden("투입 현황은 관리자·팀장·PM만 볼 수 있습니다.");
    }

    /** Planned or in-progress projects where the user is PM on an assignment that has not ended yet. */
    private static Set<Long> currentPmProjects(Data d, Long userId) {
        Set<Long> ids = new HashSet<>();
        for (ProjectAssignment a : d.byUser(userId)) {
            Project p = d.projects.get(a.getProjectId());
            if (a.getRole() == AssignmentRole.PM && !a.getEndDate().isBefore(d.today) && p != null
                    && (p.getStatus() == ProjectStatus.PLANNED || p.getStatus() == ProjectStatus.IN_PROGRESS)) {
                ids.add(p.getId());
            }
        }
        return ids;
    }

    private static List<EndingAssignment> endingAssignments(Data d, Viewer viewer, int within) {
        LocalDate today = d.today;
        LocalDate until = today.plusDays(within);
        Set<Long> onlyProjects = "PM".equals(viewer.role()) ? currentPmProjects(d, viewer.userId()) : null;
        List<EndingAssignment> list = new ArrayList<>();
        for (ProjectAssignment a : d.all) {
            if (a.getEndDate().isBefore(today) || a.getEndDate().isAfter(until)) continue;
            if (onlyProjects != null && !onlyProjects.contains(a.getProjectId())) continue;
            Project p = d.projects.get(a.getProjectId());
            LocalDate dayAfter = a.getEndDate().plusDays(1);
            List<ProjectAssignment> mine = d.byUser(a.getUserId());
            ProjectAssignment next = mine.stream().filter(o -> o.getStartDate().isAfter(a.getEndDate()))
                    .min(Comparator.comparing(ProjectAssignment::getStartDate)).orElse(null);
            int remaining = dayTotal(mine, dayAfter);
            boolean noNext = remaining == 0
                    && (next == null || next.getStartDate().isAfter(a.getEndDate().plusDays(ENDING_SOON_DAYS)));
            boolean pmGap = a.getRole() == AssignmentRole.PM && p != null && p.getEndDate().isAfter(a.getEndDate())
                    && d.byProject(p.getId()).stream().noneMatch(o -> o != a && o.getRole() == AssignmentRole.PM
                            && o.overlaps(dayAfter, dayAfter));
            NextAssignment nextView = next == null ? null : new NextAssignment(next.getProjectId(),
                    d.projectCode(next.getProjectId()), d.projectName(next.getProjectId()), next.getStartDate(),
                    next.getAllocation());
            User u = d.user(a.getUserId());
            list.add(new EndingAssignment(a.getId(), a.getUserId(), u == null ? null : u.getName(),
                    u == null ? null : d.departmentName(u.getDepartmentId()), a.getProjectId(),
                    d.projectCode(a.getProjectId()), d.projectName(a.getProjectId()), a.getRole().name(),
                    a.isOnSite(), a.getAllocation(), a.getEndDate(), ChronoUnit.DAYS.between(today, a.getEndDate()),
                    nextView, remaining, noNext, pmGap));
        }
        list.sort(Comparator.comparing((EndingAssignment e) -> !e.noNext()).thenComparing(EndingAssignment::endDate)
                .thenComparing(EndingAssignment::userName, Comparator.nullsLast(Comparator.naturalOrder())));
        return list;
    }

    private static List<MonthCell> monthCells(Data d, List<ProjectAssignment> mine, List<YearMonth> range) {
        List<MonthCell> cells = new ArrayList<>();
        for (YearMonth m : range) {
            LocalDate first = m.atDay(1);
            LocalDate last = m.atEndOfMonth();
            List<ProjectAssignment> inMonth = mine.stream().filter(a -> a.overlaps(first, last)).toList();
            List<LocalDate> days = d.businessDays(first, last);
            Integer average = null, peak = null;
            int assignedDays = 0;
            if (!days.isEmpty()) {
                int[] avgPeak = averageAndPeak(inMonth, days);
                average = avgPeak[0];
                peak = avgPeak[1];
                for (LocalDate day : days) if (dayTotal(inMonth, day) > 0) assignedDays++;
            }
            cells.add(new MonthCell(m.toString(), average, peak, assignedDays, days.size(),
                    inMonth.stream().anyMatch(ProjectAssignment::isOnSite), inMonth.stream().map(d::brief).toList()));
        }
        return cells;
    }

    /** Planned man-months: allocation × the share of each month's business days the assignment covers. */
    private static double manMonths(Data d, ProjectAssignment a) {
        double mm = 0;
        for (YearMonth m = YearMonth.from(a.getStartDate()); !m.isAfter(YearMonth.from(a.getEndDate()));
                m = m.plusMonths(1)) {
            List<LocalDate> days = d.businessDays(m.atDay(1), m.atEndOfMonth());
            if (days.isEmpty()) continue;
            long covered = days.stream().filter(day -> a.overlaps(day, day)).count();
            mm += a.getAllocation() / 100.0 * covered / days.size();
        }
        return mm;
    }

    static int dayTotal(List<ProjectAssignment> list, LocalDate day) {
        int total = 0;
        for (ProjectAssignment a : list) if (a.overlaps(day, day)) total += a.getAllocation();
        return total;
    }

    /** {rounded average, peak} of 일 투입률 over the given (non-empty) days. */
    static int[] averageAndPeak(List<ProjectAssignment> list, List<LocalDate> days) {
        long sum = 0;
        int peak = 0;
        for (LocalDate day : days) {
            int t = dayTotal(list, day);
            sum += t;
            peak = Math.max(peak, t);
        }
        return new int[] {(int) Math.round((double) sum / days.size()), peak};
    }

    private static List<YearMonth> monthRange(LocalDate today, YearMonth from, Integer months) {
        int count = months == null ? DEFAULT_MONTHS : months;
        if (count < 1 || count > MAX_MONTHS) throw badRequest("개월 수는 1에서 " + MAX_MONTHS + " 사이로 골라 주세요.");
        YearMonth start = from != null ? from : YearMonth.from(today).minusMonths(1);
        List<YearMonth> range = new ArrayList<>();
        for (int i = 0; i < count; i++) range.add(start.plusMonths(i));
        return range;
    }

    private static int statusOrder(String status) {
        return switch (status) {
            case "IN_PROGRESS" -> 0;
            case "PLANNED" -> 1;
            default -> 2;
        };
    }

    private Data load() {
        return new Data(clock.today(), users.findAll(), departments.findAll(), projects.findAll(),
                assignments.findAll(), holidays);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    /** Everything one request needs, loaded once. Holidays are fetched per year on demand. */
    private static final class Data {
        final LocalDate today;
        final List<User> users;
        final List<Department> departments;
        final Map<Long, Project> projects;
        final List<ProjectAssignment> all;
        private final Map<Long, User> usersById;
        private final Map<Long, List<ProjectAssignment>> byUser;
        private final Map<Long, List<ProjectAssignment>> byProject;
        private final HolidayRepository holidayRepository;
        private final Map<Integer, Set<LocalDate>> holidaysByYear = new HashMap<>();

        Data(LocalDate today, List<User> users, List<Department> departments, List<Project> projects,
                List<ProjectAssignment> all, HolidayRepository holidayRepository) {
            this.today = today;
            this.users = users;
            this.departments = departments;
            this.projects = projects.stream().collect(Collectors.toMap(Project::getId, p -> p, (a, b) -> a,
                    java.util.LinkedHashMap::new));
            this.all = all;
            this.usersById = users.stream().collect(Collectors.toMap(User::getId, u -> u));
            this.byUser = all.stream().collect(Collectors.groupingBy(ProjectAssignment::getUserId));
            this.byProject = all.stream().collect(Collectors.groupingBy(ProjectAssignment::getProjectId));
            this.holidayRepository = holidayRepository;
        }

        User user(Long id) {
            return usersById.get(id);
        }

        String userName(Long id) {
            User u = usersById.get(id);
            return u == null ? null : u.getName();
        }

        List<ProjectAssignment> byUser(Long userId) {
            return byUser.getOrDefault(userId, List.of());
        }

        List<ProjectAssignment> byProject(Long projectId) {
            return byProject.getOrDefault(projectId, List.of());
        }

        String departmentName(Long id) {
            if (id == null) return null;
            return departments.stream().filter(dep -> id.equals(dep.getId())).map(Department::getName).findFirst()
                    .orElse(null);
        }

        String projectCode(Long id) {
            Project p = projects.get(id);
            return p == null ? null : p.getCode();
        }

        String projectName(Long id) {
            Project p = projects.get(id);
            return p == null ? null : p.getName();
        }

        AssignmentBrief brief(ProjectAssignment a) {
            return new AssignmentBrief(a.getId(), a.getProjectId(), projectCode(a.getProjectId()),
                    projectName(a.getProjectId()), a.getRole().name(), a.isOnSite(), a.getAllocation(),
                    a.getStartDate(), a.getEndDate());
        }

        /** Users by department name (no department last), then name. */
        List<User> sortedUsers() {
            return users.stream().sorted(Comparator
                    .comparing((User u) -> departmentName(u.getDepartmentId()),
                            Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(User::getName)).toList();
        }

        List<LocalDate> businessDays(LocalDate from, LocalDate to) {
            List<LocalDate> days = new ArrayList<>();
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                DayOfWeek w = day.getDayOfWeek();
                if (w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY) continue;
                if (holidays(day.getYear()).contains(day)) continue;
                days.add(day);
            }
            return days;
        }

        private Set<LocalDate> holidays(int year) {
            return holidaysByYear.computeIfAbsent(year, y -> holidayRepository
                    .findByDateBetweenOrderByDate(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31)).stream()
                    .map(Holiday::getDate).collect(Collectors.toSet()));
        }
    }
}
