package com.example.app.attendance;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.department.Department;
import com.example.app.department.DepartmentRepository;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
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
class AttendanceControllerTest {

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

    private Long yan;      // 개발2팀 member
    private Long damian;   // 개발2팀 팀장
    private Long naira;    // 개발1팀 member
    private Long cliff;    // admin

    @BeforeEach
    void setUp() {
        clearDatabase();
        yan = save("얀", "yan@greymane.example", false);
        damian = save("데미안", "damian@greymane.example", false);
        naira = save("나이라", "naira@greymane.example", false);
        cliff = save("클리프", "cliff@greymane.example", true);
        Long dev2 = departmentRepository.save(new Department("개발2팀", null, damian)).getId();
        Long dev1 = departmentRepository.save(new Department("개발1팀", null, null)).getId();
        jdbc.update("UPDATE users SET department_id = ? WHERE id IN (?, ?)", dev2, yan, damian);
        jdbc.update("UPDATE users SET department_id = ? WHERE id = ?", dev1, naira);
        at("2027-01-13T08:55:00"); // a Wednesday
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

    private Long save(String name, String email, boolean admin) {
        User u = new User(name, email, null);
        u.setAdmin(admin);
        return userRepository.save(u).getId();
    }

    private void at(String dateTime) {
        clock.setClock(Clock.fixed(LocalDateTime.parse(dateTime).atZone(WorkClock.ZONE).toInstant(), WorkClock.ZONE));
    }

    private ResultActions postJson(String url, String json) throws Exception {
        return mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions punch(String action, Long userId) throws Exception {
        return postJson("/attendance/" + action, "{\"userId\": " + userId + "}");
    }

    private Long correction(Long userId, String date, String in, String out) throws Exception {
        String json = "{\"userId\": " + userId + ", \"workDate\": \"" + date + "\""
                + (in == null ? "" : ", \"newCheckIn\": \"" + in + "\"")
                + (out == null ? "" : ", \"newCheckOut\": \"" + out + "\"")
                + ", \"reason\": \"버튼을 깜빡했어요\"}";
        String body = postJson("/attendance/corrections", json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void checkInOnTimeThenCheckOut() throws Exception {
        punch("check-in", yan).andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value("2027-01-13"))
                .andExpect(jsonPath("$.checkIn").value("08:55:00"))
                .andExpect(jsonPath("$.status").value("WORKING"))
                .andExpect(jsonPath("$.statusLabel").value("근무 중"));
        punch("check-in", yan).andExpect(status().isConflict());
        at("2027-01-13T18:03:00");
        punch("check-out", yan).andExpect(status().isOk())
                .andExpect(jsonPath("$.checkOut").value("18:03:00"))
                .andExpect(jsonPath("$.status").value("NORMAL"));
        punch("check-out", yan).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("정정 요청")));
    }

    @Test
    void checkOutNeedsCheckIn() throws Exception {
        punch("check-out", yan).andExpect(status().isConflict());
        punch("check-in", 999999L).andExpect(status().isBadRequest());
        postJson("/attendance/check-in", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void lateAndEarlyLeave() throws Exception {
        at("2027-01-13T09:00:59");
        punch("check-in", yan).andExpect(jsonPath("$.checkIn").value("09:00:59"));
        at("2027-01-13T09:01:00");
        punch("check-in", naira);
        at("2027-01-13T17:59:00");
        punch("check-out", yan).andExpect(jsonPath("$.status").value("EARLY_LEAVE"));
        at("2027-01-13T18:00:00");
        punch("check-out", naira).andExpect(jsonPath("$.status").value("LATE"));
    }

    @Test
    void weekendWorkIsNeverLate() throws Exception {
        at("2027-01-16T11:00:00"); // Saturday
        punch("check-in", yan).andExpect(jsonPath("$.workday").value(false));
        at("2027-01-16T15:00:00");
        punch("check-out", yan).andExpect(jsonPath("$.status").value("HOLIDAY_WORK"))
                .andExpect(jsonPath("$.statusLabel").value("휴일근무"));
    }

    @Test
    void addingHolidayRejudgesRecordsOnThatDate() throws Exception {
        at("2027-01-13T10:00:00");
        punch("check-in", yan);
        at("2027-01-13T17:00:00");
        punch("check-out", yan).andExpect(jsonPath("$.status").value("LATE_EARLY_LEAVE"));
        postJson("/holidays", "{\"date\": \"2027-01-13\", \"name\": \"임시공휴일\"}").andExpect(status().isCreated());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT status FROM attendance_records WHERE user_id = ?", String.class, yan)).isEqualTo("HOLIDAY_WORK");
        mockMvc.perform(get("/attendance/today").param("userId", yan.toString()))
                .andExpect(jsonPath("$.status").value("HOLIDAY_WORK"));
        mockMvc.perform(delete("/holidays/2027-01-13")).andExpect(status().isNoContent());
        org.assertj.core.api.Assertions.assertThat(jdbc.queryForObject(
                "SELECT status FROM attendance_records WHERE user_id = ?", String.class, yan)).isEqualTo("LATE_EARLY_LEAVE");
    }

    @Test
    void onlyAdminMayDecideOwnRequestAndLeadersCannotDecideAdmins() throws Exception {
        Long own = correction(cliff, "2027-01-12", "09:00", "18:00");
        postJson("/attendance/corrections/" + own + "/approve", "{\"approverId\": " + damian + "}")
                .andExpect(status().isForbidden());
        postJson("/attendance/corrections/" + own + "/approve", "{\"approverId\": " + cliff + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selfDecided").value(true));
        // With a second admin, an admin can't decide their own any more; the other admin can.
        Long marius = save("마리우스", "marius@greymane.example", true);
        Long second = correction(cliff, "2027-01-11", "09:00", "18:00");
        postJson("/attendance/corrections/" + second + "/approve", "{\"approverId\": " + cliff + "}")
                .andExpect(status().isForbidden());
        postJson("/attendance/corrections/" + second + "/reject", "{\"approverId\": " + marius + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selfDecided").value(false));
    }

    @Test
    void monthMarksAbsentMissingCheckOutWeekendsAndHolidays() throws Exception {
        postJson("/holidays", "{\"date\": \"2027-01-11\", \"name\": \"창립기념일\"}").andExpect(status().isCreated());
        postJson("/holidays", "{\"date\": \"2027-01-11\", \"name\": \"중복\"}").andExpect(status().isConflict());
        at("2027-01-12T08:50:00");
        punch("check-in", yan);
        at("2027-01-13T10:00:00");
        mockMvc.perform(get("/attendance").param("userId", yan.toString()).param("month", "2027-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(31)))
                .andExpect(jsonPath("$[0].status").value("ABSENT"))          // Fri 1st, no record
                .andExpect(jsonPath("$[1].workday").value(false))            // Sat
                .andExpect(jsonPath("$[1].status").doesNotExist())
                .andExpect(jsonPath("$[10].holidayName").value("창립기념일"))  // Mon 11th
                .andExpect(jsonPath("$[10].status").doesNotExist())
                .andExpect(jsonPath("$[11].status").value("MISSING_CHECK_OUT"))
                .andExpect(jsonPath("$[12].status").doesNotExist())          // today, not checked in yet
                .andExpect(jsonPath("$[13].status").doesNotExist());         // future
        mockMvc.perform(get("/attendance").param("userId", yan.toString()).param("month", "2027-13"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/attendance").param("userId", yan.toString())).andExpect(status().isBadRequest());
    }

    @Test
    void leaderApprovesCorrectionForOwnTeam() throws Exception {
        Long id = correction(yan, "2027-01-12", "08:58", "18:10");
        // Duplicate pending request for the same day
        postJson("/attendance/corrections", "{\"userId\": " + yan + ", \"workDate\": \"2027-01-12\", \"newCheckIn\": \"09:00\", \"reason\": \"x\"}")
                .andExpect(status().isConflict());
        mockMvc.perform(get("/attendance").param("userId", yan.toString()).param("month", "2027-01"))
                .andExpect(jsonPath("$[11].status").value("ABSENT"))
                .andExpect(jsonPath("$[11].pendingCorrection.id").value(id));
        // Not the requester, not another team's member
        postJson("/attendance/corrections/" + id + "/approve", "{\"approverId\": " + yan + "}").andExpect(status().isForbidden());
        postJson("/attendance/corrections/" + id + "/approve", "{\"approverId\": " + naira + "}").andExpect(status().isForbidden());
        postJson("/attendance/corrections/" + id + "/approve", "{\"approverId\": " + damian + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.oldCheckIn").doesNotExist())
                .andExpect(jsonPath("$.newCheckIn").value("08:58:00"));
        postJson("/attendance/corrections/" + id + "/approve", "{\"approverId\": " + damian + "}").andExpect(status().isConflict());
        mockMvc.perform(get("/attendance").param("userId", yan.toString()).param("month", "2027-01"))
                .andExpect(jsonPath("$[11].checkIn").value("08:58:00"))
                .andExpect(jsonPath("$[11].status").value("NORMAL"))
                .andExpect(jsonPath("$[11].pendingCorrection").doesNotExist());
    }

    @Test
    void adminRejectsWithReason() throws Exception {
        Long id = correction(naira, "2027-01-12", "09:00", null);
        postJson("/attendance/corrections/" + id + "/reject", "{\"approverId\": " + cliff + ", \"reason\": \"증빙 없음\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("증빙 없음"));
        mockMvc.perform(get("/attendance/corrections").param("status", "REQUESTED")).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/attendance/corrections").param("requesterId", naira.toString())).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void rejectsBadCorrections() throws Exception {
        String base = "{\"userId\": " + yan + ", \"reason\": \"x\", ";
        postJson("/attendance/corrections", base + "\"workDate\": \"2027-01-14\", \"newCheckIn\": \"09:00\"}")
                .andExpect(status().isBadRequest()); // future
        postJson("/attendance/corrections", base + "\"workDate\": \"2027-01-12\"}")
                .andExpect(status().isBadRequest()); // no time
        postJson("/attendance/corrections", base + "\"workDate\": \"2027-01-12\", \"newCheckIn\": \"18:00\", \"newCheckOut\": \"09:00\"}")
                .andExpect(status().isBadRequest()); // order
        postJson("/attendance/corrections", base + "\"workDate\": \"2027-01-12\", \"newCheckOut\": \"18:00\"}")
                .andExpect(status().isBadRequest()); // out without in
        postJson("/attendance/corrections", "{\"userId\": " + yan + ", \"workDate\": \"2027-01-12\", \"newCheckIn\": \"09:00\", \"reason\": \" \"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void onlyAdminMarksVacation() throws Exception {
        String body = "\"userId\": " + yan + ", \"workDate\": \"2027-01-12\", \"vacation\": true}";
        mockMvc.perform(put("/attendance/vacation").contentType(MediaType.APPLICATION_JSON)
                .content("{\"actorId\": " + damian + ", " + body)).andExpect(status().isForbidden());
        mockMvc.perform(put("/attendance/vacation").contentType(MediaType.APPLICATION_JSON)
                .content("{\"actorId\": " + cliff + ", " + body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VACATION"));
    }

    @Test
    void boardShowsDepartmentRows() throws Exception {
        at("2027-01-12T09:30:00");
        punch("check-in", yan);
        at("2027-01-13T10:00:00");
        mockMvc.perform(get("/attendance/board").param("month", "2027-01")
                        .param("departmentId", String.valueOf(userRepository.findById(yan).orElseThrow().getDepartmentId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days", hasSize(31)))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[0].name").value("얀"))
                .andExpect(jsonPath("$.rows[0].cells[11].status").value("MISSING_CHECK_OUT"))
                .andExpect(jsonPath("$.rows[0].cells[0].status").value("ABSENT"));
        mockMvc.perform(get("/attendance/board").param("month", "2027-01")).andExpect(jsonPath("$.rows", hasSize(4)));
    }

    @Test
    void userWithAttendanceCannotBeDeleted() throws Exception {
        punch("check-in", naira);
        mockMvc.perform(delete("/users/" + naira)).andExpect(status().isConflict());
    }

    @Test
    void holidaysCanBeListedAndRemoved() throws Exception {
        postJson("/holidays", "{\"date\": \"2027-03-01\", \"name\": \"삼일절\"}").andExpect(status().isCreated());
        mockMvc.perform(get("/holidays").param("year", "2027")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].date").value("2027-03-01"));
        mockMvc.perform(delete("/holidays/2027-03-01")).andExpect(status().isNoContent());
        mockMvc.perform(delete("/holidays/2027-03-01")).andExpect(status().isNotFound());
    }
}
