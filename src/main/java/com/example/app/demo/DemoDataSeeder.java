package com.example.app.demo;

import com.example.app.attendance.AttendanceRecord;
import com.example.app.attendance.AttendanceCorrection;
import com.example.app.attendance.AttendanceCorrectionRepository;
import com.example.app.attendance.AttendanceRecordRepository;
import com.example.app.attendance.CorrectionStatus;
import com.example.app.attendance.AttendanceRequests;
import com.example.app.attendance.AttendanceService;
import com.example.app.attendance.AttendanceStatus;
import com.example.app.attendance.HolidayRepository;
import com.example.app.attendance.WorkClock;
import com.example.app.customer.ContractKind;
import com.example.app.customer.ContractRequest;
import com.example.app.customer.ContractResponse;
import com.example.app.customer.ContractService;
import com.example.app.customer.ContractStatus;
import com.example.app.customer.CustomerRequest;
import com.example.app.customer.CustomerService;
import com.example.app.department.Department;
import com.example.app.department.DepartmentRequest;
import com.example.app.department.DepartmentService;
import com.example.app.department.DepartmentUpdateRequest;
import com.example.app.project.AssignmentRequest;
import com.example.app.project.AssignmentResponse;
import com.example.app.project.AssignmentRole;
import com.example.app.project.FirstContract;
import com.example.app.project.Project;
import com.example.app.project.ProjectRequest;
import com.example.app.project.ProjectService;
import com.example.app.project.ProjectStatus;
import com.example.app.project.ProjectType;
import com.example.app.project.ProjectUpdateRequest;
import com.example.app.user.JobGrade;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import com.example.app.user.UserRequest;
import com.example.app.user.UserService;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fills an empty database with sample data for 회색갈기SW: 20 employees in 4 departments, 4 customers,
 * 6 projects (each with its automatic 프로젝트 번호; one 사내) with 16 assignments and 8 contracts, and attendance from the first day of last month up to yesterday
 * (so last month's board has no empty 결근 days). Dates are counted back from today, so the
 * data always looks current.
 *
 * <p>Off by default. Turn it on with {@code app.demo-data=true} (for example
 * {@code ./gradlew bootRun --args='--app.demo-data=true'}, or the env var {@code APP_DEMODATA=true}).
 * It does nothing when any user already exists, so it never touches real data.
 *
 * <p>Departments, users and projects go through the services, so the normal rules check them. Past
 * attendance is written straight to the table, because check-in and check-out only record the current time.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    static final String EMAIL_DOMAIN = "@greymane-sw.example";

    /** Fixed-date Korean public holidays; lunar ones are left for the admin to add. */
    private static final Map<LocalDate, String> HOLIDAYS = new LinkedHashMap<>();

    static {
        HOLIDAYS.put(LocalDate.of(2026, 12, 25), "성탄절");
        HOLIDAYS.put(LocalDate.of(2027, 1, 1), "신정");
        HOLIDAYS.put(LocalDate.of(2027, 3, 1), "삼일절");
        HOLIDAYS.put(LocalDate.of(2027, 5, 5), "어린이날");
        HOLIDAYS.put(LocalDate.of(2027, 6, 6), "현충일");
        HOLIDAYS.put(LocalDate.of(2027, 8, 15), "광복절");
        HOLIDAYS.put(LocalDate.of(2027, 10, 3), "개천절");
        HOLIDAYS.put(LocalDate.of(2027, 10, 9), "한글날");
        HOLIDAYS.put(LocalDate.of(2027, 12, 25), "성탄절");
    }

    private final UserService userService;
    private final UserRepository users;
    private final DepartmentService departmentService;
    private final ProjectService projectService;
    private final AttendanceService attendanceService;
    private final AttendanceRecordRepository records;
    private final HolidayRepository holidays;
    private final WorkClock clock;
    private final CustomerService customerService;
    private final ContractService contractService;
    private final AttendanceCorrectionRepository corrections;

    public DemoDataSeeder(UserService userService, UserRepository users, DepartmentService departmentService,
            ProjectService projectService, AttendanceService attendanceService, AttendanceRecordRepository records,
            HolidayRepository holidays, WorkClock clock, CustomerService customerService,
            ContractService contractService, AttendanceCorrectionRepository corrections) {
        this.corrections = corrections;
        this.customerService = customerService;
        this.contractService = contractService;
        this.userService = userService;
        this.users = users;
        this.departmentService = departmentService;
        this.projectService = projectService;
        this.attendanceService = attendanceService;
        this.records = records;
        this.holidays = holidays;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (seed()) {
            log.info("회색갈기SW 샘플 데이터를 넣었습니다 (app.demo-data=true).");
        } else {
            log.info("직원이 이미 있어 샘플 데이터를 넣지 않았습니다.");
        }
    }

    /** Seeds everything in one transaction; returns false (and changes nothing) if any user exists. */
    @Transactional
    public boolean seed() {
        if (users.count() > 0) {
            return false;
        }
        Map<String, Long> dept = seedDepartments();
        Map<String, Long> u = seedUsers(dept);
        departmentService.update(dept.get("경영지원팀"), new DepartmentUpdateRequest(null, null, u.get("마리우스")));
        departmentService.update(dept.get("개발1팀"), new DepartmentUpdateRequest(null, null, u.get("웅카")));
        departmentService.update(dept.get("개발2팀"), new DepartmentUpdateRequest(null, null, u.get("데미안")));
        departmentService.update(dept.get("UI/UX팀"), new DepartmentUpdateRequest(null, null, u.get("엘로웬")));
        seedHolidays();
        seedProjects(u, seedCustomers());
        seedAttendance(u);
        return true;
    }

    private Map<String, Long> seedDepartments() {
        Map<String, Long> ids = new LinkedHashMap<>();
        for (String name : List.of("경영지원팀", "개발1팀", "개발2팀", "UI/UX팀")) {
            Department d = departmentService.create(new DepartmentRequest(name, null, null));
            ids.put(name, d.getId());
        }
        return ids;
    }

    private record Person(String name, String emailId, JobGrade grade, String dept, String jobTitle,
            boolean admin) {
    }

    static final List<String> NAMES = List.of("클리프", "웅카", "데미안", "나이라", "얀", "마리우스", "드웨인",
            "엘라이", "엔드류", "디에데릭", "마티아스", "칼", "로니", "콘래드", "윈스턴", "엘로웬", "리셀리아", "바리",
            "아레시엘", "실비아");

    private Map<String, Long> seedUsers(Map<String, Long> dept) {
        List<Person> people = List.of(
                new Person("클리프", "kliff", JobGrade.CEO, "경영지원팀", "경영 총괄", true),
                new Person("웅카", "oongka", JobGrade.GENERAL_MANAGER, "개발1팀", "백엔드 개발", false),
                new Person("데미안", "damiane", JobGrade.DEPUTY_GENERAL_MANAGER, "개발2팀", "아키텍처", false),
                new Person("나이라", "naira", JobGrade.MANAGER, "개발1팀", "DB 설계", false),
                new Person("얀", "yann", JobGrade.ASSISTANT_MANAGER, "개발2팀", "프론트엔드 개발", false),
                new Person("마리우스", "marius", JobGrade.DEPUTY_GENERAL_MANAGER, "경영지원팀", "인사·총무", false),
                new Person("드웨인", "dwayne", JobGrade.MANAGER, "개발2팀", "백엔드 개발", false),
                new Person("엘라이", "eli", JobGrade.ASSISTANT_MANAGER, "개발1팀", "백엔드 개발", false),
                new Person("엔드류", "andrew", JobGrade.SENIOR_STAFF, "개발1팀", "프론트엔드 개발", false),
                new Person("디에데릭", "diederik", JobGrade.SENIOR_STAFF, "개발2팀", "백엔드 개발", false),
                new Person("마티아스", "matthias", JobGrade.STAFF, "개발1팀", "QA", false),
                new Person("칼", "carl", JobGrade.STAFF, "개발2팀", "QA", false),
                new Person("로니", "ronnie", JobGrade.STAFF, "개발2팀", "프론트엔드 개발", false),
                new Person("콘래드", "conrad", JobGrade.ASSISTANT_MANAGER, "개발1팀", "인프라·DevOps", false),
                new Person("윈스턴", "winston", JobGrade.STAFF, null, "회계 (계약직, 부서 미정)", false),
                new Person("엘로웬", "elowen", JobGrade.DEPUTY_GENERAL_MANAGER, "UI/UX팀", "UX 총괄", false),
                new Person("리셀리아", "lisellia", JobGrade.ASSISTANT_MANAGER, "UI/UX팀", "UI 디자인", false),
                new Person("바리", "vari", JobGrade.SENIOR_STAFF, "UI/UX팀", "UX 리서치", false),
                new Person("아레시엘", "ariesiel", JobGrade.STAFF, "UI/UX팀", "웹 퍼블리싱", false),
                new Person("실비아", "silvia", JobGrade.INTERN, "UI/UX팀", "UI 디자인 (인턴)", false));
        Map<String, Long> ids = new LinkedHashMap<>();
        int n = 1;
        for (Person p : people) {
            String phone = String.format("010-%04d-%04d", 1000 + n, 2000 + n * 7);
            User saved = userService.create(new UserRequest(p.name(), p.emailId() + EMAIL_DOMAIN, phone,
                    p.grade().name(), p.jobTitle(), dept.get(p.dept()), p.admin()));
            ids.put(p.name(), saved.getId());
            n++;
        }
        return ids;
    }

    private void seedHolidays() {
        HOLIDAYS.forEach((date, name) -> {
            if (!holidays.existsById(date)) {
                attendanceService.addHoliday(new AttendanceRequests.NewHoliday(date, name));
            }
        });
    }

    private Map<String, Long> seedCustomers() {
        Map<String, Long> ids = new LinkedHashMap<>();
        ids.put("붉은사막물산", customerService.create(new CustomerRequest("붉은사막물산", "123-45-67890", "오스틴 부장",
                "02-1234-5678", "austin@redsand.example", "물류센터 통합관제 원청")).getId());
        ids.put("파이웰 은행", customerService.create(new CustomerRequest("파이웰 은행", "234-56-78901", "베아트리체 차장",
                "02-2345-6789", null, "ERP는 해마다 새 SM 프로젝트로 재계약")).getId());
        ids.put("푸른언덕유통", customerService.create(new CustomerRequest("푸른언덕유통", "345-67-89012", "로렌 과장",
                null, "lauren@bluehill.example", null)).getId());
        ids.put("회색다리공공기관", customerService.create(new CustomerRequest("회색다리공공기관", null, null, null, null,
                "계약 협의 중")).getId());
        return ids;
    }

    /**
     * SI 2 (one on-site, one off-site) and SM 2. The on-site SI team (나이라, 엘라이, 마티아스) has nothing
     * else, so assigning any of them elsewhere shows the on-site block. For the 투입 현황 dashboard:
     * 얀 is on an SI at 60% and, for two weeks this month, an SM at 50% (the over-100% warning, a monthly
     * average under 100 with a peak of 110); 엘라이 starts on-site in the middle of this month; 로니's SM work
     * ended last month (idle, no next assignment); the shop SM ends within 30 days, with 엔드류 moving straight
     * on to the groupware SI and 웅카 left with nothing; 데미안's PM assignment on the groupware SI ends while
     * the project goes on (PM 공백 예정); 윈스턴 has no department; the 사내 project has nobody yet.
     */
    private void seedProjects(Map<String, Long> u, Map<String, Long> c) {
        LocalDate month = clock.today().withDayOfMonth(1);
        LocalDate today = clock.today();
        LocalDate logisticsStart = month.minusMonths(3);
        LocalDate logisticsEnd = month.plusMonths(5).minusDays(1);
        Project logistics = projectService.create(new ProjectRequest("물류센터 통합관제 구축", ProjectType.SI,
                ProjectStatus.IN_PROGRESS, logisticsStart, logisticsEnd,
                "고객사 물류센터에 상주하며 통합관제 시스템을 새로 만든다.", u.get("웅카"), c.get("붉은사막물산"), false,
                new FirstContract("통합관제 구축 본계약", ContractStatus.SIGNED, logisticsStart.minusDays(10), null,
                        logisticsEnd.minusMonths(1), 480_000_000L, null), null));
        Project groupware = projectService.create(new ProjectRequest("그룹웨어 모바일 전환", ProjectType.SI,
                ProjectStatus.IN_PROGRESS, month.minusMonths(1), month.plusMonths(4).minusDays(1),
                "고객사 그룹웨어를 원격으로 모바일 앱으로 옮긴다.", u.get("데미안"), c.get("회색다리공공기관"), false,
                new FirstContract("모바일 전환 구축", ContractStatus.NEGOTIATING, null, null, null, null,
                        "견적 조율 중, 착수는 먼저 함"), null));
        LocalDate shopStart = month.minusMonths(12);
        Project shop = projectService.create(new ProjectRequest("온라인 쇼핑몰 운영", ProjectType.SM,
                ProjectStatus.IN_PROGRESS, shopStart, today.plusDays(20),
                "쇼핑몰 장애 대응과 소규모 개선. 계약이 끝나면 다음 기간은 새 SM 프로젝트로 재계약한다.", u.get("웅카"),
                c.get("푸른언덕유통"), false,
                new FirstContract("쇼핑몰 운영 " + shopStart.getYear() + "~" + today.plusDays(20).getYear(),
                        ContractStatus.SIGNED, shopStart.minusDays(5), null, null, 60_000_000L,
                        "만료 후 재계약은 새 SM 프로젝트로"), null));
        LocalDate erpStart = month.minusMonths(6);
        Project erp = projectService.create(new ProjectRequest("ERP 유지보수", ProjectType.SM,
                ProjectStatus.IN_PROGRESS, erpStart, month.plusMonths(6).minusDays(1),
                "회계·인사 모듈 유지보수.", u.get("클리프"), c.get("파이웰 은행"), false,
                new FirstContract("ERP 유지보수 연간 계약", ContractStatus.SIGNED, erpStart.minusDays(7), null, null,
                        36_000_000L, null), null));
        LocalDate posStart = month.minusMonths(11);
        Project pos = projectService.create(new ProjectRequest("매장 POS 구축", ProjectType.SI,
                ProjectStatus.IN_PROGRESS, posStart, month.minusMonths(3).minusDays(1),
                "푸른언덕유통 매장 POS 교체. 끝났고 하자보수 중이다.", u.get("데미안"), c.get("푸른언덕유통"), false,
                new FirstContract("POS 구축 본계약", ContractStatus.SIGNED, posStart.minusDays(14), null, null,
                        150_000_000L, null), null));
        projectService.create(new ProjectRequest("사내 근태 시스템 고도화", ProjectType.SI, ProjectStatus.PLANNED,
                month.plusMonths(1), month.plusMonths(4).minusDays(1), "회색갈기SW 자체 업무. 고객사 없이 0원 계약.",
                u.get("마리우스"), null, true, null, "#2e8b5f"));

        assign(logistics, u.get("나이라"), AssignmentRole.PM, true, 100);
        assign(logistics, u.get("엘라이"), AssignmentRole.MEMBER, true, 100, month.plusDays(14), logisticsEnd);
        assign(logistics, u.get("마티아스"), AssignmentRole.MEMBER, true, 100);

        assign(groupware, u.get("데미안"), AssignmentRole.PM, false, 50, groupware.getStartDate(), today.plusDays(25));
        assign(groupware, u.get("얀"), AssignmentRole.MEMBER, false, 60);
        assign(groupware, u.get("디에데릭"), AssignmentRole.MEMBER, false, 100);
        assign(groupware, u.get("칼"), AssignmentRole.MEMBER, false, 50);

        assign(shop, u.get("웅카"), AssignmentRole.PM, false, 30);
        assign(shop, u.get("엔드류"), AssignmentRole.MEMBER, false, 50);
        assign(shop, u.get("콘래드"), AssignmentRole.MEMBER, false, 50);
        assign(shop, u.get("칼"), AssignmentRole.MEMBER, false, 30);

        assign(erp, u.get("드웨인"), AssignmentRole.PM, false, 50);
        assign(erp, u.get("로니"), AssignmentRole.MEMBER, false, 50, erpStart, month.minusDays(1));
        assign(erp, u.get("콘래드"), AssignmentRole.MEMBER, false, 50);
        AssignmentResponse over = assign(erp, u.get("얀"), AssignmentRole.MEMBER, false, 50, month.plusDays(7),
                month.plusDays(20));
        if (over.warnings() == null || over.warnings().isEmpty()) {
            log.warn("샘플 데이터: 얀의 투입률 초과 경고가 나오지 않았습니다.");
        }
        assign(groupware, u.get("엔드류"), AssignmentRole.MEMBER, false, 50, shop.getEndDate().plusDays(1),
                groupware.getEndDate());

        // UI/UX팀: mostly on the groupware app; 바리 also on the shop SM (ends soon, nothing next),
        // 아레시엘 publishes for the ERP screens, 실비아 (인턴) joined the groupware team this month.
        assign(groupware, u.get("엘로웬"), AssignmentRole.MEMBER, false, 30);
        assign(groupware, u.get("리셀리아"), AssignmentRole.MEMBER, false, 70);
        assign(groupware, u.get("바리"), AssignmentRole.MEMBER, false, 50);
        assign(shop, u.get("바리"), AssignmentRole.MEMBER, false, 50, month, shop.getEndDate());
        assign(erp, u.get("아레시엘"), AssignmentRole.MEMBER, false, 50);
        assign(groupware, u.get("실비아"), AssignmentRole.MEMBER, false, 50, month, groupware.getEndDate());

        seedContracts(logistics, pos);
    }

    /**
     * One example of each contract case (the first contracts come with each project above): a signed 최초
     * contract replaced by a signed 변경 (logistics), a running project with only a 협의 중 contract so it shows
     * "체결 계약 없음" (groupware), an SM contract ending within 30 days so it shows "곧 만료" (shop), a plain
     * signed contract (ERP), a completed project with 하자보수 (POS), and a 사내 project with its 0원 contract.
     * Amounts are in won, VAT excluded.
     */
    private void seedContracts(Project logistics, Project pos) {
        Long main = contractService.ofProject(logistics.getId()).get(0).id();
        contract(logistics, "1차 변경 (모바일 관제 추가)", ContractKind.CHANGE, main, ContractStatus.SIGNED,
                clock.today().minusDays(20), logistics.getStartDate(), logistics.getEndDate(), 530_000_000L,
                "범위 추가로 기간 1개월 연장, 변경 후 총액");

        projectService.update(pos.getId(), new ProjectUpdateRequest(null, null, ProjectStatus.COMPLETED, null, null,
                null, null, null, null, null, null));
        contract(pos, "POS 하자보수 (1년, 무상)", ContractKind.WARRANTY, null, ContractStatus.SIGNED,
                pos.getEndDate(), pos.getEndDate().plusDays(1), pos.getEndDate().plusYears(1), 0L, null);
    }

    private ContractResponse contract(Project p, String name, ContractKind kind, Long parentId, ContractStatus status,
            LocalDate signed, LocalDate start, LocalDate end, Long amount, String memo) {
        return contractService.create(p.getId(), new ContractRequest(name, kind, status, signed, start, end, amount,
                memo, parentId, null, null, null));
    }

    private AssignmentResponse assign(Project p, Long userId, AssignmentRole role, boolean onSite, int allocation) {
        return assign(p, userId, role, onSite, allocation, p.getStartDate(), p.getEndDate());
    }

    private AssignmentResponse assign(Project p, Long userId, AssignmentRole role, boolean onSite, int allocation,
            LocalDate start, LocalDate end) {
        return projectService.assign(p.getId(), new AssignmentRequest(userId, role, onSite, allocation, start, end));
    }

    /**
     * From the first day of last month to yesterday; today is left empty so the 내 근태 button still works. Most days are on time; a few
     * people get a scripted story so every status shows up on the board.
     */
    private void seedAttendance(Map<String, Long> u) {
        LocalDate today = clock.today();
        List<LocalDate> workdays = new ArrayList<>();
        LocalDate saturday = null;
        for (LocalDate d = today.minusMonths(1).withDayOfMonth(1); d.isBefore(today); d = d.plusDays(1)) {
            if (isWorkday(d)) {
                workdays.add(d);
            } else if (d.getDayOfWeek() == DayOfWeek.SATURDAY) {
                saturday = d;
            }
        }
        int w = workdays.size();
        // Days counted back from yesterday's side: last(1) is the latest work day before today.
        LocalDate absentDay = workdays.get(w - 6);
        LocalDate[] vacation = {workdays.get(w - 9), workdays.get(w - 8)};
        LocalDate missingOut = workdays.get(w - 2);
        LocalDate earlyDay = workdays.get(w - 4);
        LocalDate fixedDay = workdays.get(w - 12);
        LocalDate pendingDay = workdays.get(w - 1);

        Random random = new Random(20261216L);
        for (String name : NAMES) {
            Long id = u.get(name);
            for (LocalDate d : workdays) {
                LocalTime in = LocalTime.of(8, 30 + random.nextInt(30), random.nextInt(60));
                LocalTime out = LocalTime.of(18, random.nextInt(50), random.nextInt(60));
                boolean vacationDay = false;
                switch (name) {
                    case "엔드류" -> { // late now and then
                        if (d.equals(workdays.get(w - 3)) || d.equals(workdays.get(w - 7))
                                || d.equals(workdays.get(w - 15))) {
                            in = LocalTime.of(9, 5 + random.nextInt(20), random.nextInt(60));
                        }
                    }
                    case "칼" -> {
                        if (d.equals(absentDay)) {
                            continue; // no record: 결근
                        }
                        if (d.equals(workdays.get(w - 10))) {
                            in = LocalTime.of(9, 32, 10);
                        }
                    }
                    case "얀" -> vacationDay = d.equals(vacation[0]) || d.equals(vacation[1]);
                    case "로니" -> {
                        if (d.equals(earlyDay)) {
                            out = LocalTime.of(16, 10, 0);
                        }
                    }
                    case "콘래드" -> {
                        if (d.equals(missingOut)) {
                            out = null;
                        }
                    }
                    case "엘라이" -> {
                        if (d.equals(fixedDay)) {
                            in = LocalTime.of(9, 40, 0); // fixed below through an approved correction
                        }
                    }
                    case "실비아" -> { // the intern is late once
                        if (d.equals(workdays.get(w - 5))) {
                            in = LocalTime.of(9, 12, 40);
                        }
                    }
                    case "바리" -> vacationDay = d.equals(workdays.get(w - 11));
                    case "마티아스" -> {
                        if (d.equals(pendingDay)) {
                            in = LocalTime.of(9, 17, 30); // a pending correction asks to fix this
                        }
                    }
                    default -> {
                    }
                }
                save(id, d, vacationDay ? null : in, vacationDay ? null : out, vacationDay);
            }
        }
        if (saturday != null) {
            save(u.get("디에데릭"), saturday, LocalTime.of(10, 0), LocalTime.of(15, 30), false);
        }

        Long eli = u.get("엘라이");
        var approved = attendanceService.requestCorrection(new AttendanceRequests.Correction(eli, fixedDay,
                LocalTime.of(8, 50), null, "고객사 회의 후 사무실 도착이 늦어 버튼을 늦게 눌렀습니다. 08:50 출입 기록 있음."));
        attendanceService.approve(approved.id(), new AttendanceRequests.Decision(u.get("웅카"), null));
        attendanceService.requestCorrection(new AttendanceRequests.Correction(u.get("마티아스"), pendingDay,
                LocalTime.of(8, 55), null, "지하철 지연 증명서 제출. 08:55 출입 기록이 있습니다."));
        seedHomeCases(u, workdays);
    }

    /**
     * For 내 홈: 웅카 (개발1팀 팀장) has 6 requests to decide, some waiting 3 or more work days; 로니 sees a rejected
     * request that is 6 days old (gone from 내 홈 tomorrow); 디에데릭 is on vacation today. Requests are back-dated,
     * so they are saved directly rather than through the service, which stamps the current time.
     */
    private void seedHomeCases(Map<String, Long> u, List<LocalDate> workdays) {
        int w = workdays.size();
        LocalDateTime now = clock.now();
        backdated(u.get("엔드류"), workdays.get(w - 7), LocalTime.of(8, 58), null, workdays.get(w - 6).atTime(9, 30),
                "고객사 미팅 후 바로 출근했어요. 08:58 출입 기록 있음.");
        backdated(u.get("엔드류"), workdays.get(w - 3), LocalTime.of(8, 59), null, workdays.get(w - 2).atTime(9, 10),
                "출근 버튼이 늦게 눌렸어요.");
        backdated(u.get("콘래드"), workdays.get(w - 2), null, LocalTime.of(18, 20), workdays.get(w - 1).atTime(8, 50),
                "서버 점검 마치고 퇴근 버튼을 깜빡했어요.");
        backdated(u.get("나이라"), workdays.get(w - 5), null, LocalTime.of(20, 30), workdays.get(w - 5).atTime(21, 0),
                "고객사 배포 지원으로 늦게 퇴근했어요.");
        backdated(u.get("엘라이"), workdays.get(w - 10), LocalTime.of(8, 40), null, workdays.get(w - 9).atTime(9, 5),
                "상주처 출입 기록 기준으로 고쳐 주세요.");
        LocalDate earlyDay = workdays.get(w - 4);
        AttendanceCorrection rejected = backdated(u.get("로니"), earlyDay, null, LocalTime.of(18, 5),
                earlyDay.atTime(17, 0), "퇴근 버튼을 일찍 눌렀어요.");
        LocalDateTime decided = now.minusDays(6);
        if (!decided.isAfter(rejected.getCreatedAt())) decided = rejected.getCreatedAt().plusHours(1);
        rejected.decide(CorrectionStatus.REJECTED, u.get("데미안"), "병원 진료로 조퇴한 날이에요. 휴가 신청으로 바꿔 주세요.",
                decided);
        corrections.save(rejected);

        LocalDate today = clock.today();
        if (isWorkday(today)) {
            save(u.get("디에데릭"), today, null, null, true);
        }
    }

    private AttendanceCorrection backdated(Long userId, LocalDate day, LocalTime in, LocalTime out,
            LocalDateTime at, String reason) {
        Long recordId = records.findByUserIdAndWorkDate(userId, day).orElseThrow().getId();
        return corrections.save(new AttendanceCorrection(recordId, userId, in, out, reason, at));
    }

    private boolean isWorkday(LocalDate d) {
        DayOfWeek dow = d.getDayOfWeek();
        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidays.existsById(d);
    }

    private void save(Long userId, LocalDate date, LocalTime in, LocalTime out, boolean vacation) {
        AttendanceRecord r = new AttendanceRecord(userId, date);
        r.setCheckIn(in);
        r.setCheckOut(out);
        r.setVacation(vacation);
        r.setStatus(statusOf(date, in, out, vacation));
        records.save(r);
    }

    /** Same rules as AttendanceService, for past days only; the service judges again on read anyway. */
    private AttendanceStatus statusOf(LocalDate date, LocalTime in, LocalTime out, boolean vacation) {
        if (vacation) return AttendanceStatus.VACATION;
        if (in == null) return AttendanceStatus.ABSENT;
        if (out == null) return AttendanceStatus.MISSING_CHECK_OUT;
        if (!isWorkday(date)) return AttendanceStatus.HOLIDAY_WORK;
        boolean late = in.withSecond(0).isAfter(LocalTime.of(9, 0));
        boolean early = out.isBefore(LocalTime.of(18, 0));
        if (late && early) return AttendanceStatus.LATE_EARLY_LEAVE;
        if (late) return AttendanceStatus.LATE;
        if (early) return AttendanceStatus.EARLY_LEAVE;
        return AttendanceStatus.NORMAL;
    }
}
