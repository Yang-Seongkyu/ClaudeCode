package com.example.app.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.attendance.AttendanceCorrectionRepository;
import com.example.app.attendance.AttendanceRecord;
import com.example.app.attendance.AttendanceRecordRepository;
import com.example.app.attendance.AttendanceStatus;
import com.example.app.attendance.CorrectionStatus;
import com.example.app.customer.ContractRepository;
import com.example.app.customer.ContractResponse;
import com.example.app.customer.ContractService;
import com.example.app.dashboard.DashboardService;
import com.example.app.customer.CustomerRepository;
import com.example.app.department.DepartmentRepository;
import com.example.app.project.AssignmentRequest;
import com.example.app.project.Project;
import com.example.app.project.ProjectAssignmentRepository;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectService;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

/** Runs the app with app.demo-data=true on its own in-memory database, so other tests' data is untouched. */
@SpringBootTest(properties = {
        "app.demo-data=true",
        "spring.datasource.url=jdbc:h2:mem:demodb;DB_CLOSE_DELAY=-1"})
class DemoDataSeederTest {

    @Autowired private DemoDataSeeder seeder;
    @Autowired private UserRepository users;
    @Autowired private DepartmentRepository departments;
    @Autowired private ProjectRepository projects;
    @Autowired private ProjectAssignmentRepository assignments;
    @Autowired private ProjectService projectService;
    @Autowired private AttendanceRecordRepository records;
    @Autowired private AttendanceCorrectionRepository corrections;
    @Autowired private CustomerRepository customers;
    @Autowired private ContractRepository contracts;
    @Autowired private ContractService contractService;
    @Autowired private com.example.app.home.HomeService homeService;
    @Autowired private DashboardService dashboard;

    @Test
    void seedsTheCompanyOnStartupAndOnlyOnce() {
        assertThat(users.count()).isEqualTo(20);
        assertThat(departments.findAll()).hasSize(4).allSatisfy(d -> assertThat(d.getLeaderId()).isNotNull());
        assertThat(users.findAll()).filteredOn(User::isAdmin).extracting(User::getName).containsExactly("클리프");
        assertThat(projects.count()).isEqualTo(6);
        assertThat(projects.findAll()).allSatisfy(p -> assertThat(p.getCode()).matches("\\d{4}-(SI|SM)-\\d{3}"));
        assertThat(customers.count()).isEqualTo(4);
        assertThat(contracts.count()).isEqualTo(8);
        assertThat(assignments.count()).isEqualTo(22);
        assertThat(users.findAll()).filteredOn(u -> "INTERN".equals(u.getGrade())).extracting(User::getName)
                .containsExactly("실비아");

        assertThat(seeder.seed()).isFalse();
        assertThat(users.count()).isEqualTo(20);
    }

    @Test
    void attendanceShowsEveryKindOfDay() {
        Set<AttendanceStatus> statuses = records.findAll().stream().map(AttendanceRecord::getStatus)
                .collect(Collectors.toSet());
        assertThat(statuses).contains(AttendanceStatus.NORMAL, AttendanceStatus.LATE, AttendanceStatus.EARLY_LEAVE,
                AttendanceStatus.VACATION, AttendanceStatus.MISSING_CHECK_OUT, AttendanceStatus.HOLIDAY_WORK);

        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        long naira = records.findAll().stream().filter(r -> r.getUserId().equals(id.get("나이라"))).count();
        long carl = records.findAll().stream().filter(r -> r.getUserId().equals(id.get("칼"))).count();
        assertThat(carl).as("칼 has one 결근 day with no record").isEqualTo(naira - 1);

        assertThat(corrections.findAll()).extracting(c -> c.getStatus())
                .containsExactlyInAnyOrder(CorrectionStatus.APPROVED, CorrectionStatus.REJECTED,
                        CorrectionStatus.REQUESTED, CorrectionStatus.REQUESTED, CorrectionStatus.REQUESTED,
                        CorrectionStatus.REQUESTED, CorrectionStatus.REQUESTED, CorrectionStatus.REQUESTED);
    }

    @Test
    void myHomeShowsApprovalCases() {
        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        var leader = homeService.home(id.get("웅카")).approvals();
        assertThat(leader.toDecideCount()).as("more than five to decide on 웅카's home").isEqualTo(6);
        assertThat(leader.overdueCount()).isGreaterThanOrEqualTo(1);
        assertThat(homeService.home(id.get("로니")).approvals().mine())
                .extracting(c -> c.status()).containsExactly(CorrectionStatus.REJECTED);
        var empty = homeService.home(id.get("윈스턴"));
        assertThat(empty.approvals().mine()).isEmpty();
        assertThat(empty.projects().current()).isEmpty();
    }

    @Test
    void contractsShowEveryCase() {
        Map<String, Project> byName = projects.findAll().stream()
                .collect(Collectors.toMap(Project::getName, Function.identity()));
        var logistics = contractService.ofProject(byName.get("물류센터 통합관제 구축").getId());
        assertThat(logistics).extracting(ContractResponse::superseded).containsExactly(true, false);
        assertThat(logistics).allSatisfy(c -> assertThat(c.warnings()).isEmpty());
        assertThat(contractService.ofProject(byName.get("그룹웨어 모바일 전환").getId()))
                .extracting(c -> c.status().name()).containsExactly("NEGOTIATING");
        assertThat(contractService.search(null, 30)).extracting(ContractResponse::projectName)
                .containsExactly("온라인 쇼핑몰 운영");
        assertThat(byName.get("매장 POS 구축").getStatus().name()).isEqualTo("COMPLETED");
        assertThat(contractService.ofProject(byName.get("매장 POS 구축").getId()))
                .extracting(c -> c.kind().name()).containsExactly("INITIAL", "WARRANTY");
        Project internal = byName.get("사내 근태 시스템 고도화");
        assertThat(internal.isInternal()).isTrue();
        assertThat(internal.getCustomerId()).isNull();
        assertThat(contractService.ofProject(internal.getId())).singleElement()
                .satisfies(c -> assertThat(c.amount()).isZero());
    }

    @Test
    void dashboardShowsEveryCase() {
        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        Long cliff = id.get("클리프");
        var summary = dashboard.summary(cliff);
        assertThat(summary.idle()).isPositive();
        assertThat(summary.overloaded()).isPositive();
        assertThat(summary.endingSoonWithoutNext()).isPositive();

        var ending = dashboard.ending(cliff, 30).assignments();
        assertThat(ending).filteredOn(e -> e.userName().equals("웅카")).singleElement()
                .satisfies(e -> assertThat(e.noNext()).isTrue());
        assertThat(ending).filteredOn(e -> e.userName().equals("엔드류")).singleElement()
                .satisfies(e -> assertThat(e.next()).isNotNull());
        assertThat(ending).filteredOn(e -> e.userName().equals("데미안")).singleElement()
                .satisfies(e -> assertThat(e.pmGap()).isTrue());

        var people = dashboard.allocations(cliff, null, null, null).people();
        var thisMonth = summary.month();
        assertThat(people).filteredOn(r -> r.name().equals("얀")).singleElement().satisfies(r ->
                assertThat(r.months()).filteredOn(c -> c.month().equals(thisMonth)).singleElement()
                        .satisfies(c -> assertThat(c.peak()).isEqualTo(110)));
        assertThat(people).filteredOn(r -> r.name().equals("엘라이")).singleElement().satisfies(r ->
                assertThat(r.months()).filteredOn(c -> c.month().equals(thisMonth)).singleElement()
                        .satisfies(c -> assertThat(c.onSite()).isTrue()));
        assertThat(people).filteredOn(r -> r.name().equals("로니")).singleElement()
                .satisfies(r -> assertThat(r.todayAllocation()).isZero());
        assertThat(people).filteredOn(r -> r.departmentId() == null).extracting(r -> r.name())
                .containsExactly("윈스턴");
        assertThat(dashboard.projectList(cliff).projects())
                .filteredOn(p -> p.name().equals("사내 근태 시스템 고도화")).singleElement()
                .satisfies(p -> assertThat(p.nobodyAssigned()).isTrue());
    }

    @Test
    void onSiteTeamCannotJoinAnotherProject() {
        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        Map<String, Project> byName = projects.findAll().stream()
                .collect(Collectors.toMap(Project::getName, Function.identity()));
        Project erp = byName.get("ERP 유지보수");
        assertThatThrownBy(() -> projectService.assign(erp.getId(), new AssignmentRequest(id.get("나이라"), null,
                false, 10, erp.getStartDate(), erp.getEndDate())))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("상주");
    }
}
