package com.example.app.department;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.app.user.User;
import com.example.app.user.UserRepository;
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
class DepartmentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DepartmentRepository repository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbc;

    /** users and departments point at each other, so unlink them before deleting. */
    @BeforeEach
    @AfterEach
    void clearDatabase() {
        jdbc.update("DELETE FROM attendance_corrections");
        jdbc.update("DELETE FROM attendance_records");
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

    private Long createUser(String name, String email) {
        return userRepository.save(new User(name, email, null)).getId();
    }

    private Long createDepartment(String name) {
        return repository.save(new Department(name, null, null)).getId();
    }

    private ResultActions postJson(String json) throws Exception {
        return mockMvc.perform(post("/departments").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions patchJson(Long id, String json) throws Exception {
        return mockMvc.perform(patch("/departments/" + id).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void createsDepartmentWithLeader() throws Exception {
        Long leader = createUser("웅카", "oongka@greymane.example");
        postJson("{\"name\": \" 개발1팀 \", \"leaderId\": " + leader + "}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("개발1팀"))
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.leaderId").value(leader))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void listsDepartmentsOldestFirst() throws Exception {
        createDepartment("개발1팀");
        createDepartment("개발2팀");
        mockMvc.perform(get("/departments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("개발1팀"))
                .andExpect(jsonPath("$[1].name").value("개발2팀"));
    }

    @Test
    void rejectsBlankName() throws Exception {
        postJson("{\"name\": \"  \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("부서 이름을 입력해 주세요."));
    }

    @Test
    void rejectsDuplicateName() throws Exception {
        createDepartment("개발1팀");
        postJson("{\"name\": \"개발1팀\"}").andExpect(status().isConflict());
    }

    @Test
    void rejectsUnknownLeaderOrParent() throws Exception {
        postJson("{\"name\": \"개발1팀\", \"leaderId\": 999999}").andExpect(status().isBadRequest());
        postJson("{\"name\": \"개발1팀\", \"parentId\": 999999}").andExpect(status().isBadRequest());
    }

    @Test
    void returns404ForUnknownId() throws Exception {
        mockMvc.perform(get("/departments/999999")).andExpect(status().isNotFound());
    }

    @Test
    void updatesAndClearsLeaderAndParent() throws Exception {
        Long parent = createDepartment("개발본부");
        Long id = createDepartment("개발1팀");
        Long leader = createUser("웅카", "oongka@greymane.example");

        patchJson(id, "{\"name\": \"개발 1팀\", \"parentId\": " + parent + ", \"leaderId\": " + leader + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("개발 1팀"))
                .andExpect(jsonPath("$.parentId").value(parent))
                .andExpect(jsonPath("$.leaderId").value(leader));

        patchJson(id, "{\"parentId\": 0, \"leaderId\": 0}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("개발 1팀"))
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.leaderId").doesNotExist());
    }

    @Test
    void rejectsParentCycle() throws Exception {
        Long top = createDepartment("개발본부");
        Long child = createDepartment("개발1팀");
        patchJson(child, "{\"parentId\": " + top + "}").andExpect(status().isOk());

        patchJson(top, "{\"parentId\": " + child + "}").andExpect(status().isBadRequest());
        patchJson(top, "{\"parentId\": " + top + "}").andExpect(status().isBadRequest());
    }

    @Test
    void refusesToDeleteDepartmentInUse() throws Exception {
        Long id = createDepartment("개발1팀");
        Long user = createUser("나이라", "naira@greymane.example");
        mockMvc.perform(patch("/users/" + user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\": " + id + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentId").value(id));

        mockMvc.perform(delete("/departments/" + id)).andExpect(status().isConflict());

        mockMvc.perform(patch("/users/" + user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"departmentId\": 0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departmentId").doesNotExist());
        mockMvc.perform(delete("/departments/" + id)).andExpect(status().isNoContent());
    }

    @Test
    void refusesToDeleteDepartmentWithChildren() throws Exception {
        Long top = createDepartment("개발본부");
        Long child = createDepartment("개발1팀");
        patchJson(child, "{\"parentId\": " + top + "}").andExpect(status().isOk());
        mockMvc.perform(delete("/departments/" + top)).andExpect(status().isConflict());
    }

    @Test
    void deletingLeaderClearsLeaderOfDepartment() throws Exception {
        Long leader = createUser("웅카", "oongka@greymane.example");
        Long id = repository.save(new Department("개발1팀", null, leader)).getId();

        mockMvc.perform(delete("/users/" + leader)).andExpect(status().isNoContent());

        mockMvc.perform(get("/departments/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaderId").doesNotExist());
    }

    @Test
    void createsUserWithDepartmentAndAdminFlag() throws Exception {
        Long id = createDepartment("경영지원팀");
        mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"클리프\", \"email\": \"kliff@greymane.example\", "
                                + "\"departmentId\": " + id + ", \"admin\": true}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.departmentId").value(id))
                .andExpect(jsonPath("$.admin").value(true));

        mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"얀\", \"email\": \"yann@greymane.example\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.departmentId").doesNotExist())
                .andExpect(jsonPath("$.admin").value(false));
    }

    @Test
    void rejectsUserWithUnknownDepartment() throws Exception {
        mockMvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"얀\", \"email\": \"yann@greymane.example\", \"departmentId\": 999999}"))
                .andExpect(status().isBadRequest());
    }
}
