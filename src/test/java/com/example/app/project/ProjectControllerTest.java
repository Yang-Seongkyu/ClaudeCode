package com.example.app.project;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.user.User;
import com.example.app.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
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
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private Long yan;
    private Long naira;

    @BeforeEach
    void setUp() {
        clearDatabase();
        yan = userRepository.save(new User("얀", "yan@greymane.example", null)).getId();
        naira = userRepository.save(new User("나이라", "naira@greymane.example", null)).getId();
    }

    @AfterEach
    void clearDatabase() {
        jdbc.update("DELETE FROM attendance_corrections");
        jdbc.update("DELETE FROM attendance_records");
        jdbc.update("DELETE FROM project_assignments");
        jdbc.update("UPDATE contracts SET parent_contract_id = NULL"); // MySQL checks the self-reference row by row
        jdbc.update("DELETE FROM contracts");
        jdbc.update("DELETE FROM projects");
        jdbc.update("DELETE FROM customers");
        jdbc.update("UPDATE departments SET leader_id = NULL");
        jdbc.update("UPDATE users SET department_id = NULL");
        jdbc.update("DELETE FROM users");
    }

    private ResultActions send(String method, String url, String json) throws Exception {
        var builder = switch (method) {
            case "POST" -> post(url);
            case "PATCH" -> patch(url);
            default -> throw new IllegalArgumentException(method);
        };
        return mockMvc.perform(builder.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Creates a project; a null end means "far enough", since every project needs an end date. */
    private Long project(String name, String type, String start, String end) throws Exception {
        String json = "{\"name\": \"" + name + "\", \"type\": \"" + type + "\", \"startDate\": \"" + start + "\""
                + ", \"endDate\": \"" + (end == null ? "2029-12-31" : end) + "\", \"internal\": true}";
        String body = send("POST", "/projects", json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions assign(Long projectId, Long userId, String extra) throws Exception {
        return send("POST", "/projects/" + projectId + "/assignments",
                "{\"userId\": " + userId + ", " + extra + "}");
    }

    private Long assignmentId(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void createsProjectPlannedByDefault() throws Exception {
        send("POST", "/projects", "{\"name\": \" 회색갈기 ERP \", \"type\": \"SI\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\", \"internal\": true}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("회색갈기 ERP"))
                .andExpect(jsonPath("$.type").value("SI"))
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andExpect(jsonPath("$.statusLabel").value("예정"))
                .andExpect(jsonPath("$.endDate").value("2027-12-31"));
    }

    @Test
    void picksATypeColorUnlessOneIsChosen() throws Exception {
        String smJson = "{\"name\": \"%s\", \"type\": \"SM\", \"startDate\": \"2027-01-01\", "
                + "\"endDate\": \"2027-12-31\", \"internal\": true}";
        String first = send("POST", "/projects", smJson.formatted("SM 하나")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.color").value(org.hamcrest.Matchers.in(ProjectColors.SM)))
                .andReturn().getResponse().getContentAsString();
        // A second SM project gets another light red, so the two can be told apart.
        String second = send("POST", "/projects", smJson.formatted("SM 둘")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.color").value(org.hamcrest.Matchers.in(ProjectColors.SM)))
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertNotEquals(
                JsonPath.read(first, "$.color"), (Object) JsonPath.read(second, "$.color"));

        send("POST", "/projects", "{\"name\": \"SI 하나\", \"type\": \"SI\", \"startDate\": \"2027-01-01\", "
                + "\"endDate\": \"2027-12-31\", \"internal\": true, \"color\": \"#2E8B5F\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.color").value("#2e8b5f"))
                .andExpect(jsonPath("$.displayColor").value("#2e8b5f"));
        send("POST", "/projects", "{\"name\": \"잘못된 색\", \"type\": \"SI\", \"startDate\": \"2027-01-01\", "
                + "\"endDate\": \"2027-12-31\", \"internal\": true, \"color\": \"red\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("색상")));
    }

    @Test
    void changesColorEvenWhenCompletedAndFollowsTheTypeWhenAutomatic() throws Exception {
        Long p = project("유형 바뀌는 프로젝트", "SI", "2027-01-01", "2027-12-31");
        send("PATCH", "/projects/" + p, "{\"type\": \"SM\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value(org.hamcrest.Matchers.in(ProjectColors.SM)));
        send("PATCH", "/projects/" + p, "{\"color\": \"#123456\"}")
                .andExpect(jsonPath("$.color").value("#123456"));
        // A chosen color stays when the type changes.
        send("PATCH", "/projects/" + p, "{\"type\": \"SI\"}").andExpect(jsonPath("$.color").value("#123456"));
        send("PATCH", "/projects/" + p, "{\"status\": \"COMPLETED\"}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"autoColor\": true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.color").value(org.hamcrest.Matchers.in(ProjectColors.SI)));
        send("PATCH", "/projects/" + p, "{\"color\": \"#zzzzzz\"}").andExpect(status().isBadRequest());
    }

    @Test
    void endDateIsRequiredAndAssignmentsDefaultToIt() throws Exception {
        send("POST", "/projects", "{\"name\": \"끝 없는 SM\", \"type\": \"SM\", \"startDate\": \"2027-01-01\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("종료일")));
        Long p = project("ERP", "SM", "2027-01-01", "2027-12-31");
        send("PATCH", "/projects/" + p, "{\"clearEndDate\": true}").andExpect(status().isBadRequest());

        Long a = assignmentId(assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-03-01\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.endDate").value("2027-12-31")));
        send("PATCH", "/assignments/" + a, "{\"endDate\": \"2027-06-30\"}")
                .andExpect(jsonPath("$.endDate").value("2027-06-30"));
        send("PATCH", "/assignments/" + a, "{\"clearEndDate\": true}")
                .andExpect(jsonPath("$.endDate").value("2027-12-31"));
    }

    @Test
    void numbersProjectsByStartYearAndType() throws Exception {
        Long first = project("파이웰 SM 2027", "SM", "2027-01-01", null);
        project("파이웰 SM 2027 2", "SM", "2027-03-01", null);
        project("회색갈기 ERP", "SI", "2027-05-01", null);
        project("파이웰 SM 2028", "SM", "2028-01-01", null);
        mockMvc.perform(get("/projects"))
                .andExpect(jsonPath("$[0].code").value("2027-SM-001"))
                .andExpect(jsonPath("$[1].code").value("2027-SM-002"))
                .andExpect(jsonPath("$[2].code").value("2027-SI-001"))
                .andExpect(jsonPath("$[3].code").value("2028-SM-001"));

        // The number never changes, even when the start year or type does; a deleted number isn't reused
        // unless it was the latest.
        send("PATCH", "/projects/" + first, "{\"startDate\": \"2026-12-01\", \"type\": \"SI\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("2027-SM-001"));
        project("파이웰 SM 2027 3", "SM", "2027-09-01", null);
        mockMvc.perform(get("/projects")).andExpect(jsonPath("$[4].code").value("2027-SM-003"));
    }

    @Test
    void remembersCreatorAndForgetsDeletedOne() throws Exception {
        send("POST", "/projects", "{\"name\": \"ERP\", \"type\": \"SI\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\", \"internal\": true, \"createdBy\": " + naira + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdBy").value(naira));
        send("POST", "/projects", "{\"name\": \"MES\", \"type\": \"SI\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\", \"internal\": true, \"createdBy\": 999999}")
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/users/" + naira)).andExpect(status().isNoContent());
        mockMvc.perform(get("/projects")).andExpect(jsonPath("$[0].createdBy").doesNotExist());
    }

    @Test
    void rejectsBadProjects() throws Exception {
        send("POST", "/projects", "{\"name\": \"A\", \"type\": \"XX\", \"startDate\": \"2027-01-01\"}")
                .andExpect(status().isBadRequest());
        send("POST", "/projects", "{\"name\": \"A\", \"startDate\": \"2027-01-01\"}")
                .andExpect(status().isBadRequest());
        send("POST", "/projects", "{\"name\": \"A\", \"type\": \"SI\", \"startDate\": \"2027-02-01\", \"endDate\": \"2027-01-31\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("시작일이 종료일보다 늦습니다")));
        project("A", "SI", "2027-01-01", null);
        send("POST", "/projects", "{\"name\": \"A\", \"type\": \"SM\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\", \"internal\": true}")
                .andExpect(status().isConflict());
    }

    @Test
    void assignsAndListsByProjectAndUser() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        assign(p, yan, "\"role\": \"PM\", \"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("PM"))
                .andExpect(jsonPath("$.onSite").value(false))
                .andExpect(jsonPath("$.warnings", hasSize(0)));
        mockMvc.perform(get("/projects/" + p + "/assignments")).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/assignments").param("userId", String.valueOf(yan))).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get("/assignments").param("userId", String.valueOf(naira))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void assignmentMustStayInsideProjectPeriod() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-06-30");
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2026-12-31\", \"endDate\": \"2027-03-31\"")
                .andExpect(status().isBadRequest());
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-07-01\"")
                .andExpect(status().isBadRequest());
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2026-12-01\"")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("프로젝트 기간")));
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-03-01\", \"endDate\": \"2027-02-01\"")
                .andExpect(status().isBadRequest());
        assign(p, yan, "\"allocation\": 0, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-02-01\"")
                .andExpect(status().isBadRequest());
        assign(p, 999999L, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-02-01\"")
                .andExpect(status().isBadRequest());
    }

    @Test
    void onSiteOnlyForSi() throws Exception {
        Long sm = project("운영", "SM", "2027-01-01", null);
        assign(sm, yan, "\"onSite\": true, \"allocation\": 50, \"startDate\": \"2027-01-01\"")
                .andExpect(status().isBadRequest());
    }

    @Test
    void onSiteSiBlocksOverlappingAssignmentsBothWays() throws Exception {
        Long si = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long sm = project("운영", "SM", "2027-01-01", null);
        assign(si, yan, "\"onSite\": true, \"allocation\": 100, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-03-31\"")
                .andExpect(status().isCreated());
        // Starting on the on-site end date overlaps (both ends inclusive).
        assign(sm, yan, "\"allocation\": 20, \"startDate\": \"2027-03-31\"")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("상주 SI")));
        assign(sm, yan, "\"allocation\": 20, \"startDate\": \"2027-04-01\"").andExpect(status().isCreated());

        // The other way: an on-site SI can't start while another assignment runs.
        Long si2 = project("MES", "SI", "2027-01-01", "2027-12-31");
        assign(si2, naira, "\"allocation\": 50, \"startDate\": \"2027-05-01\", \"endDate\": \"2027-05-31\"")
                .andExpect(status().isCreated());
        assign(si, naira, "\"onSite\": true, \"allocation\": 100, \"startDate\": \"2027-05-31\", \"endDate\": \"2027-08-31\"")
                .andExpect(status().isConflict());
        assign(si, naira, "\"onSite\": true, \"allocation\": 100, \"startDate\": \"2027-06-01\", \"endDate\": \"2027-08-31\"")
                .andExpect(status().isCreated());
    }

    @Test
    void offSiteSiAndSmMayOverlap() throws Exception {
        Long si = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long sm1 = project("운영1", "SM", "2027-01-01", null);
        Long sm2 = project("운영2", "SM", "2027-01-01", null);
        assign(si, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"").andExpect(status().isCreated());
        assign(sm1, yan, "\"allocation\": 30, \"startDate\": \"2027-01-01\"").andExpect(status().isCreated());
        assign(sm2, yan, "\"allocation\": 20, \"startDate\": \"2027-01-01\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(0)));
    }

    @Test
    void warnsWhenTotalAllocationGoesOver100() throws Exception {
        Long si = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long sm = project("운영", "SM", "2027-01-01", null);
        assign(si, yan, "\"allocation\": 80, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-03-31\"").andExpect(status().isCreated());
        assign(sm, yan, "\"allocation\": 50, \"startDate\": \"2027-03-01\"")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(1)))
                .andExpect(jsonPath("$.warnings[0]").value("2027-03-01 ~ 2027-03-31 투입률 합계 130% (100% 초과)"));
    }

    @Test
    void onePmPerProjectAndNoDoubleAssignment() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long first = assignmentId(assign(p, yan, "\"role\": \"PM\", \"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"")
                .andExpect(status().isCreated()));
        assign(p, naira, "\"role\": \"PM\", \"allocation\": 50, \"startDate\": \"2027-07-01\", \"endDate\": \"2027-12-31\"")
                .andExpect(status().isConflict());
        assign(p, yan, "\"allocation\": 20, \"startDate\": \"2027-06-30\", \"endDate\": \"2027-07-31\"")
                .andExpect(status().isConflict());
        // Changing the existing PM itself is fine.
        send("PATCH", "/assignments/" + first, "{\"allocation\": 60}").andExpect(status().isOk())
                .andExpect(jsonPath("$.allocation").value(60));
        Long second = assignmentId(assign(p, naira, "\"allocation\": 50, \"startDate\": \"2027-07-01\", \"endDate\": \"2027-12-31\"")
                .andExpect(status().isCreated()));
        send("PATCH", "/assignments/" + second, "{\"role\": \"PM\"}").andExpect(status().isConflict());
    }

    @Test
    void completedProjectIsReadOnlyExceptStatus() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long a = assignmentId(assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"")
                .andExpect(status().isCreated()));
        send("PATCH", "/projects/" + p, "{\"status\": \"COMPLETED\"}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"name\": \"새 이름\"}").andExpect(status().isConflict());
        assign(p, naira, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"").andExpect(status().isConflict());
        send("PATCH", "/assignments/" + a, "{\"allocation\": 10}").andExpect(status().isConflict());
        mockMvc.perform(delete("/assignments/" + a)).andExpect(status().isConflict());
        // On hold stays editable.
        send("PATCH", "/projects/" + p, "{\"status\": \"ON_HOLD\"}").andExpect(status().isOk());
        send("PATCH", "/assignments/" + a, "{\"allocation\": 10}").andExpect(status().isOk());
    }

    @Test
    void typeCannotChangeOnceAssigned() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        send("PATCH", "/projects/" + p, "{\"type\": \"SM\"}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"type\": \"SI\"}").andExpect(status().isOk());
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"").andExpect(status().isCreated());
        send("PATCH", "/projects/" + p, "{\"type\": \"SM\"}").andExpect(status().isConflict());
    }

    @Test
    void projectPeriodMustStillHoldItsAssignments() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"").andExpect(status().isCreated());
        send("PATCH", "/projects/" + p, "{\"endDate\": \"2027-05-31\"}").andExpect(status().isConflict());
        send("PATCH", "/projects/" + p, "{\"startDate\": \"2027-02-01\"}").andExpect(status().isConflict());
        send("PATCH", "/projects/" + p, "{\"endDate\": \"2027-06-30\"}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"endDate\": \"2027-12-31\"}").andExpect(status().isOk());
    }

    @Test
    void cannotDeleteProjectOrUserWithAssignments() throws Exception {
        Long p = project("ERP", "SI", "2027-01-01", "2027-12-31");
        Long a = assignmentId(assign(p, yan, "\"allocation\": 50, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"")
                .andExpect(status().isCreated()));
        mockMvc.perform(delete("/projects/" + p)).andExpect(status().isConflict());
        mockMvc.perform(delete("/users/" + yan)).andExpect(status().isConflict());
        mockMvc.perform(delete("/assignments/" + a)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/projects/" + p)).andExpect(status().isNoContent());
        mockMvc.perform(delete("/users/" + yan)).andExpect(status().isNoContent());
        mockMvc.perform(get("/projects/" + p)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/assignments/" + a)).andExpect(status().isNotFound());
    }
}
