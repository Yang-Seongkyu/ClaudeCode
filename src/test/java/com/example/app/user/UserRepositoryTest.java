package com.example.app.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class UserRepositoryTest {

    @Autowired
    private UserRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void clearDatabase() {
        repository.deleteAll();
    }

    @Test
    void savesAndFindsUserByEmail() {
        User saved = repository.save(new User("홍길동", "hong@example.com", "010-1234-5678"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();

        User found = repository.findByEmail("hong@example.com").orElseThrow();
        assertThat(found.getName()).isEqualTo("홍길동");
        assertThat(found.getPhone()).isEqualTo("010-1234-5678");
        assertThat(repository.existsByEmail("hong@example.com")).isTrue();
        assertThat(repository.existsByEmail("nobody@example.com")).isFalse();
    }

    @Test
    void phoneIsOptional() {
        User saved = repository.save(new User("김철수", "kim@example.com", null));

        assertThat(repository.findById(saved.getId())).get()
                .extracting(User::getPhone).isNull();
    }

    @Test
    void rejectsDuplicateEmail() {
        repository.saveAndFlush(new User("홍길동", "dup@example.com", null));

        assertThatThrownBy(() -> repository.saveAndFlush(new User("다른사람", "dup@example.com", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMissingName() {
        assertThatThrownBy(() -> repository.saveAndFlush(new User(null, "noname@example.com", null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void storesGradeAsItsCode() {
        User saved = repository.saveAndFlush(
                new User("홍길동", "hong@example.com", null, JobGrade.GENERAL_MANAGER, "개발팀장"));

        String stored = jdbc.queryForObject("SELECT grade FROM users WHERE id = ?", String.class, saved.getId());
        assertThat(stored).isEqualTo("GENERAL_MANAGER");
        User found = repository.findById(saved.getId()).orElseThrow();
        assertThat(found.getGrade()).isEqualTo("GENERAL_MANAGER");
        assertThat(found.getGradeLabel()).isEqualTo("부장");
        assertThat(found.getJobTitle()).isEqualTo("개발팀장");
    }

    @Test
    void keepsUnknownGradeCodeWithoutLabel() {
        // No CHECK constraint on the column, so a code this version doesn't know can be in the table.
        User saved = repository.saveAndFlush(new User("홍길동", "hong@example.com", null));
        jdbc.update("UPDATE users SET grade = 'REMOVED_GRADE' WHERE id = ?", saved.getId());

        User found = repository.findAll().getFirst();
        assertThat(found.getGrade()).isEqualTo("REMOVED_GRADE");
        assertThat(found.getGradeLabel()).isNull();
    }
}
