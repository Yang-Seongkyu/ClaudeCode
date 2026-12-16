package com.example.app.user;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository repository;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

    private Long createUser(String name, String email, String phone) {
        return repository.save(new User(name, email, phone)).getId();
    }

    private ResultActions postJson(String json) throws Exception {
        return mockMvc.perform(post("/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions patchJson(Long id, String json) throws Exception {
        return mockMvc.perform(patch("/users/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void createsUser() throws Exception {
        postJson("{\"name\": \"홍길동\", \"email\": \"hong@example.com\", \"phone\": \"010-1234-5678\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("홍길동"))
                .andExpect(jsonPath("$.email").value("hong@example.com"))
                .andExpect(jsonPath("$.phone").value("010-1234-5678"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void createsUserWithoutPhone() throws Exception {
        postJson("{\"name\": \"김철수\", \"email\": \"kim@example.com\", \"phone\": \"\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test
    void rejectsBlankName() throws Exception {
        postJson("{\"name\": \"  \", \"email\": \"hong@example.com\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("이름을 입력해 주세요."))
                .andExpect(jsonPath("$.detail").value("이름을 입력해 주세요."));
    }

    @Test
    void rejectsInvalidEmail() throws Exception {
        postJson("{\"name\": \"홍길동\", \"email\": \"not-an-email\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").value("이메일 형식이 올바르지 않습니다."));
    }

    @Test
    void rejectsTooLongName() throws Exception {
        String longName = "가".repeat(51);
        postJson("{\"name\": \"" + longName + "\", \"email\": \"hong@example.com\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        postJson("{not json")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void rejectsDuplicateEmailOnCreate() throws Exception {
        createUser("홍길동", "dup@example.com", null);

        postJson("{\"name\": \"다른사람\", \"email\": \"dup@example.com\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("이미 등록된 이메일입니다: dup@example.com"));
    }

    @Test
    void listsUsersInCreationOrder() throws Exception {
        createUser("First", "first@example.com", null);
        createUser("Second", "second@example.com", "010-0000-0000");

        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("First"))
                .andExpect(jsonPath("$[1].phone").value("010-0000-0000"));
    }

    @Test
    void getsOneUser() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", null);

        mockMvc.perform(get("/users/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("hong@example.com"));
    }

    @Test
    void updatesOnlyGivenFields() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", "010-1111-2222");

        patchJson(id, "{\"name\": \"홍길순\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("홍길순"))
                .andExpect(jsonPath("$.email").value("hong@example.com"))
                .andExpect(jsonPath("$.phone").value("010-1111-2222"));

        mockMvc.perform(get("/users/" + id))
                .andExpect(jsonPath("$.name").value("홍길순"));
    }

    @Test
    void updatesEmailAndClearsPhone() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", "010-1111-2222");

        patchJson(id, "{\"email\": \"new@example.com\", \"phone\": \"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test
    void allowsKeepingOwnEmailOnUpdate() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", null);

        patchJson(id, "{\"name\": \"홍길동2\", \"email\": \"hong@example.com\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("홍길동2"));
    }

    @Test
    void rejectsDuplicateEmailOnUpdate() throws Exception {
        createUser("홍길동", "taken@example.com", null);
        Long id = createUser("김철수", "kim@example.com", null);

        patchJson(id, "{\"email\": \"taken@example.com\"}")
                .andExpect(status().isConflict());

        mockMvc.perform(get("/users/" + id))
                .andExpect(jsonPath("$.email").value("kim@example.com"));
    }

    @Test
    void rejectsBlankNameOnUpdate() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", null);

        patchJson(id, "{\"name\": \" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").value("이름을 입력해 주세요."));
    }

    @Test
    void returnsNotFoundWhenUpdatingMissingUser() throws Exception {
        patchJson(9999L, "{\"name\": \"누구\"}")
                .andExpect(status().isNotFound());
    }

    @Test
    void deletesUser() throws Exception {
        Long id = createUser("임시", "temp@example.com", null);

        mockMvc.perform(delete("/users/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/users/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundForMissingUser() throws Exception {
        mockMvc.perform(get("/users/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("사용자 9999을(를) 찾을 수 없습니다."));

        mockMvc.perform(delete("/users/9999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createsUserWithGradeAndJobTitle() throws Exception {
        postJson("{\"name\": \"홍길동\", \"email\": \"hong@example.com\", "
                + "\"grade\": \"MANAGER\", \"jobTitle\": \" 백엔드 개발 · 팀장 \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grade").value("MANAGER"))
                .andExpect(jsonPath("$.gradeLabel").value("과장"))
                .andExpect(jsonPath("$.jobTitle").value("백엔드 개발 · 팀장"));
    }

    @Test
    void createsUserWithEmptyGradeAndJobTitleAsUnset() throws Exception {
        postJson("{\"name\": \"김철수\", \"email\": \"kim@example.com\", \"grade\": \"\", \"jobTitle\": \"  \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grade").doesNotExist())
                .andExpect(jsonPath("$.gradeLabel").doesNotExist())
                .andExpect(jsonPath("$.jobTitle").doesNotExist());
    }

    @Test
    void rejectsUnknownGrade() throws Exception {
        postJson("{\"name\": \"홍길동\", \"email\": \"hong@example.com\", \"grade\": \"KING\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("알 수 없는 직급입니다: KING"));

        mockMvc.perform(get("/users"))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void rejectsGradeInWrongCase() throws Exception {
        postJson("{\"name\": \"홍길동\", \"email\": \"hong@example.com\", \"grade\": \"manager\"}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsTooLongJobTitle() throws Exception {
        String longTitle = "가".repeat(51);
        postJson("{\"name\": \"홍길동\", \"email\": \"hong@example.com\", \"jobTitle\": \"" + longTitle + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.jobTitle").value("담당업무(직책)는 50자 이하로 입력해 주세요."));
    }

    @Test
    void updatesAndClearsGradeAndJobTitle() throws Exception {
        Long id = repository.save(new User("홍길동", "hong@example.com", null, JobGrade.STAFF, "QA")).getId();

        patchJson(id, "{\"grade\": \"ASSISTANT_MANAGER\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("ASSISTANT_MANAGER"))
                .andExpect(jsonPath("$.gradeLabel").value("대리"))
                .andExpect(jsonPath("$.jobTitle").value("QA"));

        patchJson(id, "{\"grade\": \"\", \"jobTitle\": \"\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").doesNotExist())
                .andExpect(jsonPath("$.jobTitle").doesNotExist())
                .andExpect(jsonPath("$.name").value("홍길동"));
    }

    @Test
    void rejectsUnknownGradeOnUpdate() throws Exception {
        Long id = repository.save(new User("홍길동", "hong@example.com", null, JobGrade.STAFF, null)).getId();

        patchJson(id, "{\"grade\": \"KING\"}")
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/users/" + id))
                .andExpect(jsonPath("$.grade").value("STAFF"));
    }

    @Test
    void checksJobTitleLengthOnUpdate() throws Exception {
        Long id = createUser("홍길동", "hong@example.com", null);

        patchJson(id, "{\"jobTitle\": \"" + "가".repeat(51) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.jobTitle").exists());

        patchJson(id, "{\"jobTitle\": \"" + "가".repeat(50) + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobTitle").value("가".repeat(50)));
    }

    @Test
    void keepsGradeWhenOnlyJobTitleChanges() throws Exception {
        Long id = repository.save(new User("홍길동", "hong@example.com", null, JobGrade.MANAGER, "QA")).getId();

        patchJson(id, "{\"jobTitle\": \"백엔드 개발\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("MANAGER"))
                .andExpect(jsonPath("$.jobTitle").value("백엔드 개발"));
    }

    @Test
    void rollsBackOtherFieldsWhenGradeIsUnknownOnUpdate() throws Exception {
        Long id = repository.save(new User("홍길동", "hong@example.com", null, JobGrade.STAFF, null)).getId();

        patchJson(id, "{\"name\": \"홍길순\", \"grade\": \"KING\"}")
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/users/" + id))
                .andExpect(jsonPath("$.name").value("홍길동"))
                .andExpect(jsonPath("$.grade").value("STAFF"));
    }

    @Test
    void listsUsersWithGrades() throws Exception {
        repository.save(new User("홍길동", "hong@example.com", null, JobGrade.CEO, "경영"));
        createUser("김철수", "kim@example.com", null);

        mockMvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].grade").value("CEO"))
                .andExpect(jsonPath("$[0].gradeLabel").value("대표"))
                .andExpect(jsonPath("$[0].jobTitle").value("경영"))
                .andExpect(jsonPath("$[1].gradeLabel").doesNotExist());
    }

    @Test
    void listsGradesLowestFirst() throws Exception {
        mockMvc.perform(get("/users/grades"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(JobGrade.values().length)))
                .andExpect(jsonPath("$[0].code").value("INTERN"))
                .andExpect(jsonPath("$[0].label").value("인턴"))
                .andExpect(jsonPath("$[0].rank").value(1))
                .andExpect(jsonPath("$[4].label").value("과장"));
    }

    @Test
    void rejectsNonNumericId() throws Exception {
        mockMvc.perform(get("/users/abc"))
                .andExpect(status().isBadRequest());
    }
}
