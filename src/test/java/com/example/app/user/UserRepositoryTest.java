package com.example.app.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
class UserRepositoryTest {

    @Autowired
    private UserRepository repository;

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
}
