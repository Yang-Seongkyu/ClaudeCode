package com.example.app.customer;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.attendance.WorkClock;
import com.example.app.project.Project;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectStatus;
import com.example.app.project.ProjectType;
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
class CustomerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private WorkClock clock;

    @Autowired
    private ProjectRepository projects;

    private int codes;

    @BeforeEach
    void setUp() {
        clearDatabase();
    }

    @AfterEach
    void clearDatabase() {
        clock.setClock(null);
        jdbc.update("DELETE FROM project_assignments");
        jdbc.update("UPDATE contracts SET parent_contract_id = NULL"); // MySQL checks the self-reference row by row
        jdbc.update("DELETE FROM contracts");
        jdbc.update("DELETE FROM projects");
        jdbc.update("DELETE FROM customers");
    }

    private ResultActions send(String method, String url, String json) throws Exception {
        var builder = switch (method) {
            case "POST" -> post(url);
            case "PATCH" -> patch(url);
            default -> throw new IllegalArgumentException(method);
        };
        return mockMvc.perform(builder.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static Long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private Long customer(String name) throws Exception {
        return id(send("POST", "/customers", "{\"name\": \"" + name + "\"}").andExpect(status().isCreated()));
    }

    /**
     * Saves a project straight to the database with no contract, like one made before every project needed
     * a first contract (V9), so these tests can add contracts one by one.
     */
    private Long project(String name, Long customerId, String start, String end) {
        return projects.save(new Project("T-" + (++codes), name, ProjectType.SM, ProjectStatus.PLANNED,
                LocalDate.parse(start), LocalDate.parse(end == null ? "2029-12-31" : end), null, null, customerId,
                false)).getId();
    }

    private ResultActions contract(Long projectId, String json) throws Exception {
        return send("POST", "/projects/" + projectId + "/contracts", json);
    }

    // ----- customers -----

    @Test
    void createsListsUpdatesAndDeletesCustomers() throws Exception {
        Long id = id(send("POST", "/customers", """
                {"name": " 붉은사막물산 ", "businessNumber": "123-45-67890", "contactName": "클리프",
                 "contactEmail": "cliff@redsand.example"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("붉은사막물산"))
                .andExpect(jsonPath("$.contactPhone").doesNotExist()));
        customer("파이웰 은행");

        mockMvc.perform(get("/customers")).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("붉은사막물산"));

        send("PATCH", "/customers/" + id, "{\"contactName\": \"\", \"memo\": \"SI 주요 고객\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contactName").doesNotExist())
                .andExpect(jsonPath("$.memo").value("SI 주요 고객"))
                .andExpect(jsonPath("$.businessNumber").value("123-45-67890"));

        mockMvc.perform(delete("/customers/" + id)).andExpect(status().isNoContent());
        mockMvc.perform(get("/customers/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void rejectsBadOrDuplicateCustomers() throws Exception {
        customer("붉은사막물산");
        send("POST", "/customers", "{\"name\": \"붉은사막물산\"}").andExpect(status().isConflict());
        send("POST", "/customers", "{}").andExpect(status().isBadRequest());
        send("POST", "/customers", "{\"name\": \"  \"}").andExpect(status().isBadRequest());
        send("POST", "/customers", "{\"name\": \"A\", \"businessNumber\": \"abc\"}")
                .andExpect(status().isBadRequest());
        send("POST", "/customers", "{\"name\": \"A\", \"contactEmail\": \"not-mail\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerWithProjectsCannotBeDeleted() throws Exception {
        Long c = customer("파이웰 은행");
        project("파이웰 SM", c, "2027-01-01", null);
        mockMvc.perform(delete("/customers/" + c)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("프로젝트가 연결된")));
    }

    @Test
    void projectRejectsUnknownCustomer() throws Exception {
        send("POST", "/projects", "{\"name\": \"P\", \"type\": \"SI\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\", \"customerId\": 9999}")
                .andExpect(status().isBadRequest());
    }

    // ----- contracts -----

    @Test
    void addsContractsToAProjectWithACustomer() throws Exception {
        Long c = customer("파이웰 은행");
        Long p = project("파이웰 SM", c, "2027-01-01", null);

        contract(p, """
                {"name": "2027 유지보수", "status": "SIGNED", "signedDate": "2026-12-20",
                 "startDate": "2027-01-01", "endDate": "2027-12-31", "amount": 120000000}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("INITIAL"))
                .andExpect(jsonPath("$.kindLabel").value("최초"))
                .andExpect(jsonPath("$.statusLabel").value("체결"))
                .andExpect(jsonPath("$.customerName").value("파이웰 은행"))
                .andExpect(jsonPath("$.projectName").value("파이웰 SM"))
                .andExpect(jsonPath("$.amount").value(120000000))
                .andExpect(jsonPath("$.warnings", hasSize(0)));
        contract(p, """
                {"name": "하자보수", "kind": "WARRANTY", "startDate": "2028-01-01", "endDate": "2028-12-31"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEGOTIATING"))
                .andExpect(jsonPath("$.amount").doesNotExist());

        mockMvc.perform(get("/projects/" + p + "/contracts")).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].kind").value("WARRANTY"));
        mockMvc.perform(get("/contracts?customerId=" + c)).andExpect(jsonPath("$", hasSize(2)));
        mockMvc.perform(get("/contracts?customerId=" + customer("다른 고객"))).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void contractNeedsACustomerOnTheProject() throws Exception {
        Long p = project("고객 없는 프로젝트", null, "2027-01-01", null);
        contract(p, "{\"name\": \"계약\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("고객사")));
    }

    @Test
    void rejectsInvalidContracts() throws Exception {
        Long p = project("P", customer("C"), "2027-01-01", null);
        contract(p, "{\"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}").andExpect(status().isBadRequest());
        contract(p, "{\"name\": \"x\", \"startDate\": \"2027-01-01\"}").andExpect(status().isBadRequest());
        contract(p, "{\"name\": \"x\", \"startDate\": \"2027-07-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isBadRequest());
        contract(p, "{\"name\": \"x\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\", \"amount\": -1}")
                .andExpect(status().isBadRequest());
        contract(p, "{\"name\": \"x\", \"status\": \"SIGNED\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("금액")));
        contract(p, "{\"name\": \"x\", \"kind\": \"WHAT\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isBadRequest());
        contract(9999L, "{\"name\": \"x\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void warnsWhenOutsideProjectPeriodOrOverlappingSignedContracts() throws Exception {
        Long p = project("붉은사막 SI", customer("붉은사막물산"), "2027-01-01", "2027-06-30");
        contract(p, """
                {"name": "본계약", "status": "SIGNED", "startDate": "2027-01-01", "endDate": "2027-06-30", "amount": 300000000}""")
                .andExpect(jsonPath("$.warnings", hasSize(0)));
        contract(p, """
                {"name": "하자보수", "status": "SIGNED", "startDate": "2027-06-30", "endDate": "2027-12-31", "amount": 0}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(2)))
                .andExpect(jsonPath("$.warnings[0]", containsString("프로젝트 기간")))
                .andExpect(jsonPath("$.warnings[1]", containsString("본계약")));
        // A contract still being negotiated doesn't warn about overlap.
        contract(p, """
                {"name": "추가 협의", "startDate": "2027-03-01", "endDate": "2027-06-30"}""")
                .andExpect(jsonPath("$.warnings", hasSize(0)));
    }

    @Test
    void updatesAndDeletesContracts() throws Exception {
        Long p = project("P", customer("C"), "2027-01-01", null);
        Long k = id(contract(p, "{\"name\": \"x\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\", \"amount\": 5}"));

        send("PATCH", "/contracts/" + k, "{\"status\": \"SIGNED\", \"signedDate\": \"2026-12-30\", \"memo\": \"메모\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SIGNED"))
                .andExpect(jsonPath("$.amount").value(5))
                .andExpect(jsonPath("$.signedDate").value("2026-12-30"));
        send("PATCH", "/contracts/" + k, "{\"clearAmount\": true}").andExpect(status().isBadRequest());
        send("PATCH", "/contracts/" + k, "{\"endDate\": \"2026-12-31\"}").andExpect(status().isBadRequest());
        mockMvc.perform(delete("/contracts/" + k)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("해지")));
        send("PATCH", "/contracts/" + k, "{\"status\": \"TERMINATED\"}").andExpect(status().isBadRequest());
        send("PATCH", "/contracts/" + k, "{\"status\": \"TERMINATED\", \"terminatedDate\": \"2026-12-31\"}")
                .andExpect(status().isBadRequest());
        send("PATCH", "/contracts/" + k, "{\"status\": \"TERMINATED\", \"terminatedDate\": \"2027-02-28\", \"clearSignedDate\": true, \"memo\": \"\"}")
                .andExpect(jsonPath("$.signedDate").doesNotExist())
                .andExpect(jsonPath("$.terminatedDate").value("2027-02-28"))
                .andExpect(jsonPath("$.memo").doesNotExist());
        // Back to 협의 중 (오등록 정리): the terminated date goes away and it can be deleted.
        send("PATCH", "/contracts/" + k, "{\"status\": \"NEGOTIATING\"}")
                .andExpect(jsonPath("$.terminatedDate").doesNotExist());

        contract(p, "{\"name\": \"다른 계약\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}");
        mockMvc.perform(delete("/contracts/" + k)).andExpect(status().isNoContent());
        mockMvc.perform(get("/contracts/" + k)).andExpect(status().isNotFound());
    }

    @Test
    void completedProjectContractsAreReadOnly() throws Exception {
        Long p = project("P", customer("C"), "2027-01-01", null);
        Long k = id(contract(p, "{\"name\": \"x\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}"));
        send("PATCH", "/projects/" + p, "{\"status\": \"COMPLETED\"}").andExpect(status().isOk());

        send("PATCH", "/contracts/" + k, "{\"name\": \"y\"}").andExpect(status().isConflict());
        mockMvc.perform(delete("/contracts/" + k)).andExpect(status().isConflict());
        contract(p, "{\"name\": \"z\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}")
                .andExpect(status().isConflict());

        // 하자보수 can still be added and edited, and any contract can still be terminated.
        Long w = id(contract(p, "{\"name\": \"하자보수\", \"kind\": \"WARRANTY\", \"startDate\": \"2027-07-01\", \"endDate\": \"2028-06-30\"}")
                .andExpect(status().isCreated()));
        send("PATCH", "/contracts/" + w, "{\"status\": \"SIGNED\", \"amount\": 0}").andExpect(status().isOk());
        send("PATCH", "/contracts/" + k, "{\"status\": \"TERMINATED\", \"terminatedDate\": \"2027-03-31\", \"memo\": \"범위 축소\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terminatedDate").value("2027-03-31"));
        mockMvc.perform(get("/projects/" + p + "/contracts")).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void projectCustomerIsFixedOnceItHasContracts() throws Exception {
        Long c1 = customer("C1");
        Long c2 = customer("C2");
        Long p = project("P", null, "2027-01-01", null);
        send("PATCH", "/projects/" + p, "{\"customerId\": " + c1 + "}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.customerId").value(c1));
        send("PATCH", "/projects/" + p, "{\"customerId\": 9999}").andExpect(status().isBadRequest());

        Long k = id(contract(p, "{\"name\": \"x\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-30\"}"));
        // Only 협의 중 contracts: the customer may still change, and the contract follows it.
        send("PATCH", "/projects/" + p, "{\"customerId\": " + c2 + "}").andExpect(status().isOk());
        mockMvc.perform(get("/contracts/" + k)).andExpect(jsonPath("$.customerName").value("C2"));
        // A customer project can't go back to having no customer.
        send("PATCH", "/projects/" + p, "{\"clearCustomer\": true}").andExpect(status().isBadRequest());
        send("PATCH", "/contracts/" + k, "{\"status\": \"SIGNED\", \"amount\": 1}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"customerId\": " + c1 + "}").andExpect(status().isConflict());
        mockMvc.perform(delete("/projects/" + p)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("계약")));
        send("PATCH", "/contracts/" + k, "{\"status\": \"NEGOTIATING\"}").andExpect(status().isOk());
        send("PATCH", "/projects/" + p, "{\"customerId\": " + c2 + ", \"name\": \"P2\"}").andExpect(status().isOk());

        // The last contract stays; deleting the project takes its 협의 중 contracts with it.
        mockMvc.perform(delete("/contracts/" + k)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("마지막 계약")));
        mockMvc.perform(delete("/projects/" + p)).andExpect(status().isNoContent());
        mockMvc.perform(get("/contracts/" + k)).andExpect(status().isNotFound());
    }

    @Test
    void latestSignedChangeReplacesTheOriginalAmount() throws Exception {
        Long p = project("붉은사막 SI", customer("붉은사막물산"), "2026-01-01", "2026-12-31");
        Long original = id(contract(p, """
                {"name": "본계약", "status": "SIGNED", "startDate": "2026-01-01", "endDate": "2026-06-30", "amount": 120000000}"""));

        contract(p, "{\"name\": \"변경\", \"kind\": \"CHANGE\", \"startDate\": \"2026-01-01\", \"endDate\": \"2026-07-31\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("원계약")));
        contract(p, "{\"name\": \"x\", \"parentContractId\": " + original + ", \"startDate\": \"2026-01-01\", \"endDate\": \"2026-07-31\"}")
                .andExpect(status().isBadRequest());

        Long change1 = id(contract(p, "{\"name\": \"1차 변경\", \"kind\": \"CHANGE\", \"parentContractId\": " + original
                + ", \"status\": \"SIGNED\", \"amount\": 140000000, \"startDate\": \"2026-01-01\", \"endDate\": \"2026-07-31\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.warnings", hasSize(0)))
                .andExpect(jsonPath("$.superseded").value(false)));
        contract(p, "{\"name\": \"변경의 변경\", \"kind\": \"CHANGE\", \"parentContractId\": " + change1
                + ", \"startDate\": \"2026-01-01\", \"endDate\": \"2026-07-31\"}").andExpect(status().isBadRequest());
        Long change2 = id(contract(p, "{\"name\": \"2차 변경\", \"kind\": \"CHANGE\", \"parentContractId\": " + original
                + ", \"status\": \"SIGNED\", \"amount\": 150000000, \"startDate\": \"2026-01-01\", \"endDate\": \"2026-08-31\"}"));

        mockMvc.perform(get("/projects/" + p + "/contracts"))
                .andExpect(jsonPath("$[0].superseded").value(true))
                .andExpect(jsonPath("$[1].superseded").value(true))
                .andExpect(jsonPath("$[2].id").value(change2))
                .andExpect(jsonPath("$[2].superseded").value(false));

        send("PATCH", "/contracts/" + original, "{\"kind\": \"CHANGE\", \"parentContractId\": " + change2 + "}")
                .andExpect(status().isBadRequest());
        send("PATCH", "/contracts/" + original, "{\"status\": \"NEGOTIATING\"}").andExpect(status().isOk());
        mockMvc.perform(delete("/contracts/" + original)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail", containsString("변경 계약")));
    }

    @Test
    void listsSignedContractsEndingSoon() throws Exception {
        clock.setClock(Clock.fixed(LocalDateTime.parse("2027-06-01T10:00").atZone(WorkClock.ZONE).toInstant(),
                WorkClock.ZONE));
        Long p = project("P", customer("C"), "2026-01-01", null);
        contract(p, "{\"name\": \"끝남\", \"status\": \"SIGNED\", \"amount\": 1, \"startDate\": \"2026-06-01\", \"endDate\": \"2027-05-31\"}");
        contract(p, "{\"name\": \"오늘 끝\", \"status\": \"SIGNED\", \"amount\": 1, \"startDate\": \"2026-06-01\", \"endDate\": \"2027-06-01\"}");
        contract(p, "{\"name\": \"30일째\", \"status\": \"SIGNED\", \"amount\": 1, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-07-01\"}");
        contract(p, "{\"name\": \"31일째\", \"status\": \"SIGNED\", \"amount\": 1, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-07-02\"}");
        contract(p, "{\"name\": \"협의 중\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-10\"}");
        Long replaced = id(contract(p, "{\"name\": \"바뀐 원계약\", \"status\": \"SIGNED\", \"amount\": 1, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-06-15\"}"));
        contract(p, "{\"name\": \"연장 변경\", \"kind\": \"CHANGE\", \"parentContractId\": " + replaced
                + ", \"status\": \"SIGNED\", \"amount\": 2, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-09-30\"}");

        mockMvc.perform(get("/contracts?expiringWithinDays=30"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("오늘 끝"))
                .andExpect(jsonPath("$[1].name").value("30일째"));
        mockMvc.perform(get("/contracts?expiringWithinDays=-1")).andExpect(status().isBadRequest());
    }

    // ----- new projects: first contract and 사내 projects -----

    @Test
    void newCustomerProjectNeedsACustomerAndAFirstContract() throws Exception {
        Long c = customer("파이웰 은행");
        String base = "\"name\": \"파이웰 SM\", \"type\": \"SM\", \"startDate\": \"2027-01-01\", \"endDate\": \"2027-12-31\"";
        send("POST", "/projects", "{" + base + ", \"contract\": {}}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("고객사")));
        send("POST", "/projects", "{" + base + ", \"customerId\": " + c + "}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("첫 계약")));
        send("POST", "/projects", "{" + base + ", \"customerId\": " + c + ", \"internal\": true}")
                .andExpect(status().isBadRequest());
        send("POST", "/projects", "{" + base + ", \"customerId\": " + c + ", \"contract\": {\"status\": \"TERMINATED\"}}")
                .andExpect(status().isBadRequest());

        // An empty first contract is 협의 중, named after the project, over the project period.
        Long p = id(send("POST", "/projects", "{" + base + ", \"customerId\": " + c + ", \"contract\": {}}")
                .andExpect(status().isCreated()));
        mockMvc.perform(get("/projects/" + p + "/contracts")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("파이웰 SM"))
                .andExpect(jsonPath("$[0].kind").value("INITIAL"))
                .andExpect(jsonPath("$[0].status").value("NEGOTIATING"))
                .andExpect(jsonPath("$[0].startDate").value("2027-01-01"))
                .andExpect(jsonPath("$[0].endDate").value("2027-12-31"));

        Long q = id(send("POST", "/projects", "{\"name\": \"파이웰 SI\", \"type\": \"SI\", \"status\": \"COMPLETED\","
                + " \"startDate\": \"2026-01-01\", \"endDate\": \"2026-06-30\", \"customerId\": " + c + ","
                + " \"contract\": {\"name\": \"본계약\", \"status\": \"SIGNED\", \"signedDate\": \"2025-12-20\", \"amount\": 90000000}}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("COMPLETED")));
        mockMvc.perform(get("/projects/" + q + "/contracts"))
                .andExpect(jsonPath("$[0].name").value("본계약"))
                .andExpect(jsonPath("$[0].amount").value(90000000));
        // A signed first contract keeps the project (and its contracts) from being deleted.
        mockMvc.perform(delete("/projects/" + q)).andExpect(status().isConflict());
    }

    @Test
    void internalProjectHasNoCustomerAndZeroWonContracts() throws Exception {
        Long c = customer("C");
        Long p = id(send("POST", "/projects", "{\"name\": \"사내 근태 고도화\", \"type\": \"SM\", \"internal\": true,"
                + " \"startDate\": \"2027-01-01\", \"endDate\": \"2027-03-31\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.internal").value(true))
                .andExpect(jsonPath("$.customerId").doesNotExist()));
        Long k = ((Number) JsonPath.read(mockMvc.perform(get("/projects/" + p + "/contracts"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("SIGNED"))
                .andExpect(jsonPath("$[0].amount").value(0))
                .andReturn().getResponse().getContentAsString(), "$[0].id")).longValue();

        send("PATCH", "/contracts/" + k, "{\"amount\": 1000}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail", containsString("0원")));
        contract(p, "{\"name\": \"추가\", \"amount\": 5, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-03-31\"}")
                .andExpect(status().isBadRequest());
        contract(p, "{\"name\": \"추가\", \"amount\": 0, \"startDate\": \"2027-01-01\", \"endDate\": \"2027-03-31\"}")
                .andExpect(status().isCreated());
        send("PATCH", "/projects/" + p, "{\"customerId\": " + c + "}").andExpect(status().isBadRequest());

        // A 사내 project's 0원 contracts don't hold it back from being deleted.
        mockMvc.perform(delete("/projects/" + p)).andExpect(status().isNoContent());
        mockMvc.perform(get("/contracts/" + k)).andExpect(status().isNotFound());
    }
}
