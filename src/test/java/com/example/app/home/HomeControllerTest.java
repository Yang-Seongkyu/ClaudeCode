package com.example.app.home;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.attendance.WorkClock;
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
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class HomeControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private DepartmentRepository departmentRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ProjectAssignmentRepository assignmentRepository;
    @Autowired private WorkClock clock;
    @Autowired private JdbcTemplate jdbc;

    private Long yan;      // 개발2팀 member
    private Long damian;   // 개발2팀 팀장
    private Long carl;     // 개발2팀 member
    private Long winston;  // no department
    private Long cliff;    // the only admin

    @BeforeEach
    void setUp() {
        clearDatabase();
        yan = save("얀", "yan@greymane.example", false);
        damian = save("데미안", "damian@greymane.example", false);
        carl = save("칼", "carl@greymane.example", false);
        winston = save("윈스턴", "winston@greymane.example", false);
        cliff = save("클리프", "cliff@greymane.example", true);
        Long dev2 = departmentRepository.save(new Department("개발2팀", null, damian)).getId();
        jdbc.update("UPDATE users SET department_id = ? WHERE id IN (?, ?, ?)", dev2, yan, damian, carl);
        jdbc.update("UPDATE users SET grade = 'ASSISTANT_MANAGER', job_title = '프론트엔드 개발' WHERE id = ?", yan);
        at("2027-01-13T08:30:00"); // a Wednesday, before 09:00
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
    void showsWhoIAmAndAnEmptyHome() throws Exception {
        home(yan).andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2027-01-13"))
                .andExpect(jsonPath("$.me.name").value("얀"))
                .andExpect(jsonPath("$.me.gradeLabel").value("대리"))
                .andExpect(jsonPath("$.me.jobTitle").value("프론트엔드 개발"))
                .andExpect(jsonPath("$.me.departmentName").value("개발2팀"))
                .andExpect(jsonPath("$.me.leaderOf", hasSize(0)))
                .andExpect(jsonPath("$.me.pm").value(false))
                .andExpect(jsonPath("$.today.checkIn").value(nullValue()))
                .andExpect(jsonPath("$.projects.totalAllocation").value(0))
                .andExpect(jsonPath("$.projects.current", hasSize(0)))
                .andExpect(jsonPath("$.approvals.approver").value(false))
                .andExpect(jsonPath("$.approvals.toDecide", hasSize(0)))
                .andExpect(jsonPath("$.approvals.mine", hasSize(0)))
                .andExpect(jsonPath("$.roles.leader", hasSize(0)))
                .andExpect(jsonPath("$.roles.pm", hasSize(0)))
                .andExpect(jsonPath("$.roles.admin").value(nullValue()));
        home(winston).andExpect(jsonPath("$.me.departmentName").value(nullValue()));
        mockMvc.perform(get("/home").param("viewerId", "999999")).andExpect(status().isBadRequest());
    }

    @Test
    void listsMyCurrentAndUpcomingAssignments() throws Exception {
        Project shop = project("2027-SM-001", "쇼핑몰 운영", ProjectType.SM, "2026-06-01", "2027-12-31");
        Project erp = project("2027-SI-001", "ERP 구축", ProjectType.SI, "2026-10-01", "2027-02-05");
        Project next = project("2027-SI-002", "물류 관제", ProjectType.SI, "2027-02-01", "2027-06-30");
        assign(shop, yan, AssignmentRole.MEMBER, 50, "2026-06-01", "2027-12-31");
        assign(erp, yan, AssignmentRole.PM, 60, "2026-10-01", "2027-02-05");
        assign(next, yan, AssignmentRole.MEMBER, 100, "2027-02-06", "2027-06-30");

        home(yan).andExpect(jsonPath("$.projects.totalAllocation").value(110))
                .andExpect(jsonPath("$.projects.current", hasSize(2)))
                // the one ending first comes first
                .andExpect(jsonPath("$.projects.current[0].code").value("2027-SI-001"))
                .andExpect(jsonPath("$.projects.current[0].role").value("PM"))
                .andExpect(jsonPath("$.projects.current[0].type").value("SI 비상주"))
                .andExpect(jsonPath("$.projects.current[0].daysLeft").value(23))
                .andExpect(jsonPath("$.projects.current[0].endingSoon").value(true))
                .andExpect(jsonPath("$.projects.current[1].endingSoon").value(false))
                .andExpect(jsonPath("$.projects.upcoming", hasSize(1)))
                .andExpect(jsonPath("$.projects.upcoming[0].daysUntilStart").value(24))
                .andExpect(jsonPath("$.projects.next").value(nullValue()))
                .andExpect(jsonPath("$.me.pm").value(true));

        // Nothing now or within 30 days: the next one later is shown instead.
        Project later = project("2027-SI-003", "공공 포털", ProjectType.SI, "2027-04-01", "2027-09-30");
        assign(later, carl, AssignmentRole.MEMBER, 100, "2027-04-01", "2027-09-30");
        home(carl).andExpect(jsonPath("$.projects.current", hasSize(0)))
                .andExpect(jsonPath("$.projects.upcoming", hasSize(0)))
                .andExpect(jsonPath("$.projects.next.code").value("2027-SI-003"));
    }

    @Test
    void leaderSeesRequestsToDecideAndOldOnesByWorkDays() throws Exception {
        at("2027-01-08T10:00:00"); // Friday
        correction(yan, "2027-01-07", "08:50");
        at("2027-01-12T10:00:00"); // Tuesday: Mon, Tue = 2 work days
        correction(carl, "2027-01-11", "08:55");
        home(damian).andExpect(jsonPath("$.approvals.approver").value(true))
                .andExpect(jsonPath("$.approvals.toDecideCount").value(2))
                .andExpect(jsonPath("$.approvals.overdueCount").value(0))
                .andExpect(jsonPath("$.approvals.toDecide[0].correction.requesterName").value("얀"))
                .andExpect(jsonPath("$.approvals.toDecide[0].businessDays").value(2));

        at("2027-01-13T10:00:00"); // Wednesday: the Friday request is on its 3rd work day
        home(damian).andExpect(jsonPath("$.approvals.overdueCount").value(1))
                .andExpect(jsonPath("$.approvals.toDecide[0].overdue").value(true))
                .andExpect(jsonPath("$.approvals.toDecide[1].overdue").value(false))
                .andExpect(jsonPath("$.roles.leader[0].undecided").value(2));

        // A holiday does not count as a work day.
        postJson("/holidays", "{\"date\": \"2027-01-12\", \"name\": \"테스트 공휴일\"}").andExpect(status().isCreated());
        home(damian).andExpect(jsonPath("$.approvals.toDecide[0].businessDays").value(2))
                .andExpect(jsonPath("$.approvals.overdueCount").value(0));

        // A member of another department, and the requester themself, have nothing to decide.
        home(yan).andExpect(jsonPath("$.approvals.toDecide", hasSize(0)))
                .andExpect(jsonPath("$.approvals.mine", hasSize(1)));
        // The admin may decide every employee's request.
        home(cliff).andExpect(jsonPath("$.approvals.toDecideCount").value(2));
    }

    @Test
    void myRequestsStayWhilePendingAndForSevenDaysAfterDecision() throws Exception {
        at("2026-11-02T10:00:00");
        Long old = correction(yan, "2026-10-30", "08:50");
        at("2027-01-04T10:00:00");
        Long rejected = correction(yan, "2026-12-31", "08:40");
        postJson("/attendance/corrections/" + rejected + "/reject",
                "{\"approverId\": " + damian + ", \"reason\": \"출입 기록과 달라요\"}").andExpect(status().isOk());

        at("2027-01-11T09:59:00"); // 7 days later, a minute before the decision time
        home(yan).andExpect(jsonPath("$.approvals.mine", hasSize(2)))
                .andExpect(jsonPath("$.approvals.mine[?(@.id == " + old + ")].status").value("REQUESTED"))
                .andExpect(jsonPath("$.approvals.mine[?(@.id == " + rejected + ")].rejectReason")
                        .value("출입 기록과 달라요"))
                .andExpect(jsonPath("$.month.pendingCorrections").value(1));
        at("2027-01-11T10:01:00");
        home(yan).andExpect(jsonPath("$.approvals.mine", hasSize(1)))
                .andExpect(jsonPath("$.approvals.mine[0].id").value(old));
    }

    @Test
    void theOnlyAdminDecidesTheirOwnRequestAndItCountsOnce() throws Exception {
        at("2027-01-12T10:00:00");
        correction(cliff, "2027-01-11", "08:45");
        home(cliff).andExpect(jsonPath("$.approvals.toDecideCount").value(1))
                .andExpect(jsonPath("$.approvals.mine", hasSize(1)));
    }

    @Test
    void remindsAboutYesterdaysMissingCheckOut() throws Exception {
        at("2027-01-12T08:40:00");
        punch("check-in", yan);
        at("2027-01-13T08:30:00");
        home(yan).andExpect(jsonPath("$.missedCheckOut.date").value("2027-01-12"))
                .andExpect(jsonPath("$.missedCheckOut.correctionPending").value(false))
                .andExpect(jsonPath("$.month.missingCheckOut").value(1));
        correctionOut(yan, "2027-01-12", "18:10");
        home(yan).andExpect(jsonPath("$.missedCheckOut.correctionPending").value(true));
        home(carl).andExpect(jsonPath("$.missedCheckOut").value(nullValue()));
    }

    @Test
    void leaderAlertCountsPeopleNotInOnlyAfterNine() throws Exception {
        punch("check-in", damian); // 08:30
        put("/attendance/vacation", "{\"actorId\": " + cliff + ", \"userId\": " + carl
                + ", \"workDate\": \"2027-01-13\", \"vacation\": true}");
        home(damian).andExpect(jsonPath("$.roles.leader", hasSize(1)))
                .andExpect(jsonPath("$.roles.leader[0].members").value(3))
                .andExpect(jsonPath("$.roles.leader[0].checkedIn").value(1))
                .andExpect(jsonPath("$.roles.leader[0].onVacation").value(1))
                .andExpect(jsonPath("$.roles.leader[0].notYetIn").value(nullValue()));
        at("2027-01-13T09:20:00");
        home(damian).andExpect(jsonPath("$.roles.leader[0].notYetIn").value(1));
        punch("check-in", yan); // 09:20, late
        home(damian).andExpect(jsonPath("$.roles.leader[0].notYetIn").value(0))
                .andExpect(jsonPath("$.roles.leader[0].late").value(1));
        at("2027-01-16T10:00:00"); // Saturday
        home(damian).andExpect(jsonPath("$.roles.leader[0].workday").value(false))
                .andExpect(jsonPath("$.roles.leader[0].notYetIn").value(nullValue()));
    }

    @Test
    void pmAndAdminAlerts() throws Exception {
        Project erp = project("2027-SI-001", "ERP 구축", ProjectType.SI, "2026-10-01", "2027-06-30");
        assign(erp, damian, AssignmentRole.PM, 50, "2026-10-01", "2027-01-31"); // PM leaves before the end
        assign(erp, yan, AssignmentRole.MEMBER, 100, "2026-10-01", "2027-01-20");
        home(damian).andExpect(jsonPath("$.roles.pm", hasSize(1)))
                .andExpect(jsonPath("$.roles.pm[0].code").value("2027-SI-001"))
                .andExpect(jsonPath("$.roles.pm[0].endingAssignments").value(2))
                .andExpect(jsonPath("$.roles.pm[0].pmGap").value(true));
        home(yan).andExpect(jsonPath("$.roles.pm", hasSize(0)));
        // The project has a customer but no contract, as projects made before contracts were required.
        home(cliff).andExpect(jsonPath("$.roles.admin.noContract").value(1))
                .andExpect(jsonPath("$.roles.admin.expiringContracts").value(0));
    }

    // ----- helpers -----

    private ResultActions home(Long viewerId) throws Exception {
        return mockMvc.perform(get("/home").param("viewerId", String.valueOf(viewerId)));
    }

    private Long save(String name, String email, boolean admin) {
        User u = new User(name, email, null);
        u.setAdmin(admin);
        return userRepository.save(u).getId();
    }

    private Project project(String code, String name, ProjectType type, String start, String end) {
        Long customer = jdbc.queryForObject("SELECT COUNT(*) FROM customers", Long.class) == 0
                ? insertCustomer() : jdbc.queryForObject("SELECT MIN(id) FROM customers", Long.class);
        return projectRepository.save(new Project(code, name, type, ProjectStatus.IN_PROGRESS,
                LocalDate.parse(start), LocalDate.parse(end), null, null, customer, false));
    }

    private Long insertCustomer() {
        jdbc.update("INSERT INTO customers (name, created_at) VALUES ('붉은사막물산', CURRENT_TIMESTAMP)");
        return jdbc.queryForObject("SELECT MIN(id) FROM customers", Long.class);
    }

    private void assign(Project p, Long userId, AssignmentRole role, int allocation, String start, String end) {
        assignmentRepository.save(new ProjectAssignment(p.getId(), userId, role, false, allocation,
                LocalDate.parse(start), LocalDate.parse(end)));
    }

    private void at(String dateTime) {
        clock.setClock(Clock.fixed(LocalDateTime.parse(dateTime).atZone(WorkClock.ZONE).toInstant(), WorkClock.ZONE));
    }

    private ResultActions postJson(String url, String json) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private void put(String url, String json) throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(url)
                .contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isOk());
    }

    private void punch(String action, Long userId) throws Exception {
        postJson("/attendance/" + action, "{\"userId\": " + userId + "}").andExpect(status().isOk());
    }

    private Long correction(Long userId, String date, String in) throws Exception {
        return send("{\"userId\": " + userId + ", \"workDate\": \"" + date + "\", \"newCheckIn\": \"" + in
                + "\", \"reason\": \"버튼을 깜빡했어요\"}");
    }

    private Long correctionOut(Long userId, String date, String out) throws Exception {
        return send("{\"userId\": " + userId + ", \"workDate\": \"" + date + "\", \"newCheckOut\": \"" + out
                + "\", \"reason\": \"퇴근 버튼을 깜빡했어요\"}");
    }

    private Long send(String json) throws Exception {
        String body = postJson("/attendance/corrections", json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
