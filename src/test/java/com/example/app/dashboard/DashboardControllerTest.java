package com.example.app.dashboard;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.attendance.WorkClock;
import com.example.app.department.Department;
import com.example.app.department.DepartmentRepository;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * 투입 현황 dashboard. Today is Wednesday 2027-01-13; January 2027 has 21 business days, February 20.
 *
 * <pre>
 * P1 2027-SI-001 진행 중 01-01..03-31: 나이라 PM 100% ..01-31, 얀 상주 100% ..02-10, 데미안 60% 01-18..01-29
 * P2 2026-SM-001 진행 중 2026-07-01..12-31: 데미안 60% 2026-12-01.., 얀 50% 02-11.., 웅카 30% 2026-12-01..01-20
 * P3 2027-SI-002 예정 03-01..06-30: nobody
 * </pre>
 */
@SpringBootTest
@AutoConfigureMockMvc
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private WorkClock clock;

    @Autowired
    private JdbcTemplate jdbc;

    private Long cliff;   // admin, no department
    private Long damian;  // 개발2팀 팀장
    private Long yan;     // 개발2팀
    private Long naira;   // 개발1팀, PM of P1
    private Long ungka;   // no department
    private Long p1;
    private Long p2;

    @BeforeEach
    void setUp() {
        clearDatabase();
        cliff = save("클리프", true);
        damian = save("데미안", false);
        yan = save("얀", false);
        naira = save("나이라", false);
        ungka = save("웅카", false);
        Long dev2 = departmentRepository.save(new Department("개발2팀", null, damian)).getId();
        Long dev1 = departmentRepository.save(new Department("개발1팀", null, null)).getId();
        jdbc.update("UPDATE users SET department_id = ? WHERE id IN (?, ?)", dev2, yan, damian);
        jdbc.update("UPDATE users SET department_id = ? WHERE id = ?", dev1, naira);
        p1 = project("2027-SI-001", "붉은사막 물류 SI", "SI", "IN_PROGRESS", "2027-01-01", "2027-03-31");
        p2 = project("2026-SM-001", "파이웰 은행 SM", "SM", "IN_PROGRESS", "2026-07-01", "2027-12-31");
        project("2027-SI-002", "회색갈기 포털", "SI", "PLANNED", "2027-03-01", "2027-06-30");
        assign(p1, naira, "PM", false, 100, "2027-01-01", "2027-01-31");
        assign(p1, yan, "MEMBER", true, 100, "2027-01-01", "2027-02-10");
        assign(p1, damian, "MEMBER", false, 60, "2027-01-18", "2027-01-29");
        assign(p2, damian, "MEMBER", false, 60, "2026-12-01", "2027-12-31");
        assign(p2, yan, "MEMBER", false, 50, "2027-02-11", "2027-12-31");
        assign(p2, ungka, "MEMBER", false, 30, "2026-12-01", "2027-01-20");
        clock.setClock(Clock.fixed(LocalDateTime.parse("2027-01-13T10:00:00").atZone(WorkClock.ZONE).toInstant(),
                WorkClock.ZONE));
    }

    @AfterEach
    void clearDatabase() {
        clock.setClock(null);
        jdbc.update("DELETE FROM attendance_corrections");
        jdbc.update("DELETE FROM attendance_records");
        jdbc.update("DELETE FROM holidays");
        jdbc.update("DELETE FROM project_assignments");
        jdbc.update("UPDATE contracts SET parent_contract_id = NULL"); // MySQL checks the self-reference row by row
        jdbc.update("DELETE FROM contracts");
        jdbc.update("DELETE FROM projects");
        jdbc.update("DELETE FROM customers");
        jdbc.update("UPDATE users SET department_id = NULL");
        jdbc.update("UPDATE departments SET parent_id = NULL, leader_id = NULL");
        jdbc.update("DELETE FROM departments");
        jdbc.update("DELETE FROM users");
    }

    @Test
    void summaryCountsProjectsIdlePeopleEndingAssignmentsAndOverloads() throws Exception {
        get("/dashboard/summary?viewerId=" + cliff).andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2027-01-13"))
                .andExpect(jsonPath("$.month").value("2027-01"))
                .andExpect(jsonPath("$.inProgressSi").value(1))
                .andExpect(jsonPath("$.inProgressSm").value(1))
                .andExpect(jsonPath("$.inProgressInternal").value(0))
                // 나이라 100, 얀 100, 데미안 89, 웅카 20, 클리프 0
                .andExpect(jsonPath("$.averageAllocation").value(62))
                .andExpect(jsonPath("$.idle").value(1))
                .andExpect(jsonPath("$.endingSoon").value(4))
                .andExpect(jsonPath("$.endingSoonWithoutNext").value(2))
                .andExpect(jsonPath("$.overloaded").value(1))
                .andExpect(jsonPath("$.viewer.role").value("ADMIN"));
    }

    @Test
    void onlyAdminsLeadersAndCurrentPmsMayLook() throws Exception {
        get("/dashboard/summary?viewerId=" + damian).andExpect(status().isOk())
                .andExpect(jsonPath("$.viewer.role").value("LEADER"));
        get("/dashboard/summary?viewerId=" + naira).andExpect(status().isOk())
                .andExpect(jsonPath("$.viewer.role").value("PM"));
        get("/dashboard/allocations?viewerId=" + yan).andExpect(status().isForbidden());
        get("/dashboard/projects").andExpect(status().isForbidden());
        // 나이라's PM assignment ends 01-31; from 02-01 she is no longer a PM.
        clock.setClock(Clock.fixed(LocalDateTime.parse("2027-02-01T10:00:00").atZone(WorkClock.ZONE).toInstant(),
                WorkClock.ZONE));
        get("/dashboard/summary?viewerId=" + naira).andExpect(status().isForbidden());
    }

    @Test
    void everyoneMayLookWhileNoAdminExists() throws Exception {
        jdbc.update("UPDATE users SET is_admin = FALSE");
        get("/dashboard/summary?viewerId=" + yan).andExpect(status().isOk());
        get("/dashboard/summary").andExpect(status().isOk());
    }

    @Test
    void allocationTableShowsMonthlyAverageAndPeakPerPerson() throws Exception {
        get("/dashboard/allocations?viewerId=" + cliff).andExpect(status().isOk())
                .andExpect(jsonPath("$.months", hasSize(6)))
                .andExpect(jsonPath("$.months[0]").value("2026-12"))
                .andExpect(jsonPath("$.people[*].name")
                        .value(org.hamcrest.Matchers.contains("나이라", "데미안", "얀", "웅카", "클리프")))
                .andExpect(jsonPath("$.people[1].departmentName").value("개발2팀"))
                .andExpect(jsonPath("$.people[1].todayAllocation").value(60))
                .andExpect(jsonPath("$.people[1].months[1].month").value("2027-01"))
                .andExpect(jsonPath("$.people[1].months[1].average").value(89))
                .andExpect(jsonPath("$.people[1].months[1].peak").value(120))
                .andExpect(jsonPath("$.people[1].months[1].businessDays").value(21))
                .andExpect(jsonPath("$.people[1].months[1].assignments", hasSize(2)))
                .andExpect(jsonPath("$.people[2].months[1].onSite").value(true))
                .andExpect(jsonPath("$.people[2].months[2].average").value(70))
                .andExpect(jsonPath("$.people[2].months[2].peak").value(100))
                .andExpect(jsonPath("$.people[3].months[1].average").value(20))
                .andExpect(jsonPath("$.people[3].months[1].assignedDays").value(14))
                .andExpect(jsonPath("$.people[4].months[1].average").value(0));
        get("/dashboard/allocations?viewerId=" + cliff + "&from=2027-02&months=2&departmentId="
                + departmentRepository.findAll().stream().filter(d -> d.getName().equals("개발2팀")).findFirst()
                        .orElseThrow().getId())
                .andExpect(jsonPath("$.months", hasSize(2)))
                .andExpect(jsonPath("$.people", hasSize(2)));
        get("/dashboard/allocations?viewerId=" + cliff + "&months=0").andExpect(status().isBadRequest());
    }

    @Test
    void holidaysAreNotBusinessDays() throws Exception {
        jdbc.update("INSERT INTO holidays (holiday_date, name) VALUES (DATE '2027-01-01', '신정')");
        get("/dashboard/allocations?viewerId=" + cliff + "&from=2027-01&months=1")
                .andExpect(jsonPath("$.people[3].months[0].businessDays").value(20))
                .andExpect(jsonPath("$.people[3].months[0].assignedDays").value(13));
    }

    @Test
    void endingAssignmentsPutPeopleWithoutNextWorkFirst() throws Exception {
        get("/dashboard/ending-assignments?viewerId=" + damian).andExpect(status().isOk())
                .andExpect(jsonPath("$.withinDays").value(30))
                .andExpect(jsonPath("$.assignments[*].userName")
                        .value(org.hamcrest.Matchers.contains("웅카", "나이라", "데미안", "얀")))
                .andExpect(jsonPath("$.assignments[0].noNext").value(true))
                .andExpect(jsonPath("$.assignments[0].daysLeft").value(7))
                .andExpect(jsonPath("$.assignments[1].pmGap").value(true))
                .andExpect(jsonPath("$.assignments[2].noNext").value(false))
                .andExpect(jsonPath("$.assignments[2].remainingAllocation").value(60))
                .andExpect(jsonPath("$.assignments[3].next.projectCode").value("2026-SM-001"))
                .andExpect(jsonPath("$.assignments[3].next.startDate").value("2027-02-11"))
                .andExpect(jsonPath("$.assignments[3].remainingAllocation").value(50))
                .andExpect(jsonPath("$.assignments[3].noNext").value(false));
        // A PM sees only their own projects' assignments.
        get("/dashboard/ending-assignments?viewerId=" + naira)
                .andExpect(jsonPath("$.assignments", hasSize(3)));
        get("/dashboard/ending-assignments?viewerId=" + cliff + "&withinDays=10")
                .andExpect(jsonPath("$.assignments", hasSize(1)));
    }

    @Test
    void availabilityUsesAverageFreeAndMarksPartlyShortPeople() throws Exception {
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-02-01&end=2027-02-28&allocation=30")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessDays").value(20))
                .andExpect(jsonPath("$.past").value(false))
                .andExpect(jsonPath("$.candidates[*].name")
                        .value(org.hamcrest.Matchers.contains("나이라", "웅카", "클리프", "데미안", "얀")))
                .andExpect(jsonPath("$.candidates[3].maxFree").value(40))
                .andExpect(jsonPath("$.candidates[3].partlyShort").value(false))
                .andExpect(jsonPath("$.candidates[4].peak").value(100))
                .andExpect(jsonPath("$.candidates[4].averageFree").value(30))
                .andExpect(jsonPath("$.candidates[4].partlyShort").value(true))
                .andExpect(jsonPath("$.candidates[4].overlapping", hasSize(2)));
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-02-01&end=2027-02-28&allocation=50")
                .andExpect(jsonPath("$.candidates", hasSize(3)));
    }

    @Test
    void onSiteSearchNeedsNoOverlapButTheDayAfterAnEndIsFree() throws Exception {
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-02-01&end=2027-02-05&onSite=true")
                .andExpect(jsonPath("$.candidates[*].name")
                        .value(org.hamcrest.Matchers.contains("나이라", "웅카", "클리프")));
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-01-31&end=2027-02-05&onSite=true")
                .andExpect(jsonPath("$.candidates[*].name")
                        .value(org.hamcrest.Matchers.contains("웅카", "클리프")));
    }

    @Test
    void availabilityRejectsBadPeriods() throws Exception {
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-02-10&end=2027-02-01")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("시작일보다 빠릅니다")));
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-01-01&end=2028-06-01")
                .andExpect(status().isBadRequest());
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-01-16&end=2027-01-17")
                .andExpect(status().isBadRequest());
        get("/dashboard/availability?viewerId=" + cliff + "&start=2027-01-04&end=2027-01-08")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.past").value(true));
    }

    @Test
    void projectListShowsProgressHeadcountPmAndPlannedManMonths() throws Exception {
        get("/dashboard/projects?viewerId=" + naira).andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[*].code")
                        .value(org.hamcrest.Matchers.contains("2026-SM-001", "2027-SI-001", "2027-SI-002")))
                .andExpect(jsonPath("$.projects[0].headcount").value(2))
                .andExpect(jsonPath("$.projects[0].noPm").value(true))
                .andExpect(jsonPath("$.projects[1].progress").value(14))
                .andExpect(jsonPath("$.projects[1].headcount").value(2))
                .andExpect(jsonPath("$.projects[1].pmName").value("나이라"))
                .andExpect(jsonPath("$.projects[1].onSite").value(true))
                .andExpect(jsonPath("$.projects[1].plannedManMonths").value(2.69))
                .andExpect(jsonPath("$.projects[2].progressNote").value("시작 전"))
                .andExpect(jsonPath("$.projects[2].nobodyAssigned").value(true));
    }

    @Test
    void myScheduleIsOpenToThePersonThemself() throws Exception {
        get("/dashboard/my-schedule?userId=" + yan).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("얀"))
                .andExpect(jsonPath("$.months", hasSize(6)))
                .andExpect(jsonPath("$.months[2].average").value(70));
        get("/dashboard/my-schedule?userId=99999").andExpect(status().isNotFound());
    }

    @Test
    void timelineShowsOnlyPeopleAssignedInTheYearWithOneBarPerAssignment() throws Exception {
        get("/dashboard/timeline?viewerId=" + cliff + "&from=2027-01").andExpect(status().isOk())
                .andExpect(jsonPath("$.months", hasSize(12)))
                .andExpect(jsonPath("$.months[11]").value("2027-12"))
                // P3 has nobody, so it is not listed; projects follow the start date.
                .andExpect(jsonPath("$.projects[*].code")
                        .value(org.hamcrest.Matchers.contains("2026-SM-001", "2027-SI-001")))
                // Projects without a stored color are shown in their type's family: SM light red, SI blue.
                .andExpect(jsonPath("$.projects[0].color").value(org.hamcrest.Matchers.in(
                        com.example.app.project.ProjectColors.SM)))
                .andExpect(jsonPath("$.projects[1].color").value(org.hamcrest.Matchers.in(
                        com.example.app.project.ProjectColors.SI)))
                // 클리프 has no assignment and is left out.
                .andExpect(jsonPath("$.people[*].name")
                        .value(org.hamcrest.Matchers.contains("나이라", "데미안", "얀", "웅카")))
                .andExpect(jsonPath("$.people[0].kind").value("EMPLOYEE"))
                .andExpect(jsonPath("$.people[1].bars", hasSize(2)))
                .andExpect(jsonPath("$.people[1].bars[0].projectId").value(p2))
                .andExpect(jsonPath("$.people[1].bars[0].startDate").value("2026-12-01"))
                .andExpect(jsonPath("$.people[1].bars[0].continuesBefore").value(true))
                .andExpect(jsonPath("$.people[1].bars[0].continuesAfter").value(false))
                .andExpect(jsonPath("$.people[1].bars[1].allocation").value(60));
        get("/dashboard/timeline?viewerId=" + cliff + "&from=2026-01").andExpect(status().isOk())
                .andExpect(jsonPath("$.people[*].name").value(org.hamcrest.Matchers.contains("데미안", "웅카")))
                .andExpect(jsonPath("$.people[0].bars[0].continuesAfter").value(true));
        // Default: 5 months before this month (2026-08 .. 2027-07); 웅카's bar starts inside the range.
        get("/dashboard/timeline?viewerId=" + cliff).andExpect(status().isOk())
                .andExpect(jsonPath("$.months[0]").value("2026-08"))
                .andExpect(jsonPath("$.people[3].name").value("웅카"))
                .andExpect(jsonPath("$.people[3].bars[0].continuesBefore").value(false));
    }

    @Test
    void timelineForOneProjectListsItsPeopleByStartWithEveryStint() throws Exception {
        assign(p1, yan, "MEMBER", false, 50, "2027-03-02", "2027-03-31"); // back after a gap
        get("/dashboard/timeline?viewerId=" + cliff + "&from=2027-01&projectId=" + p1).andExpect(status().isOk())
                .andExpect(jsonPath("$.projectId").value(p1))
                .andExpect(jsonPath("$.projects", hasSize(2)))
                .andExpect(jsonPath("$.people[*].name")
                        .value(org.hamcrest.Matchers.contains("나이라", "얀", "데미안")))
                .andExpect(jsonPath("$.people[1].bars", hasSize(2)))
                .andExpect(jsonPath("$.people[1].bars[0].endDate").value("2027-02-10"))
                .andExpect(jsonPath("$.people[1].bars[1].startDate").value("2027-03-02"))
                .andExpect(jsonPath("$.people[2].bars", hasSize(1)));
    }

    @Test
    void timelineChecksViewerYearAndProject() throws Exception {
        get("/dashboard/timeline?viewerId=" + yan).andExpect(status().isForbidden());
        get("/dashboard/timeline?viewerId=" + cliff + "&from=1999-12").andExpect(status().isBadRequest());
        get("/dashboard/timeline?viewerId=" + cliff + "&projectId=99999").andExpect(status().isNotFound());
    }

    private ResultActions get(String url) throws Exception {
        return mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(url));
    }

    private Long save(String name, boolean admin) {
        User u = new User(name, name.hashCode() + "@greymane.example", null);
        u.setAdmin(admin);
        return userRepository.save(u).getId();
    }

    private Long project(String code, String name, String type, String status, String start, String end) {
        jdbc.update("INSERT INTO projects (code, name, type, status, start_date, end_date, created_at, internal) "
                + "VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP, FALSE)", code, name, type, status,
                java.sql.Date.valueOf(start), java.sql.Date.valueOf(end));
        return jdbc.queryForObject("SELECT id FROM projects WHERE code = ?", Long.class, code);
    }

    private void assign(Long project, Long user, String role, boolean onSite, int allocation, String start,
            String end) {
        jdbc.update("INSERT INTO project_assignments (project_id, user_id, role, on_site, allocation, start_date, "
                + "end_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)", project, user, role,
                onSite, allocation, java.sql.Date.valueOf(start), java.sql.Date.valueOf(end));
    }
}
