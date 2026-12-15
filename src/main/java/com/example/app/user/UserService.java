package com.example.app.user;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Business logic for users; the controller calls this, and this calls the repository. */
@Service
@Transactional
public class UserService {

    private final UserRepository repository;

    public UserService(UserRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<User> findAll() {
        return repository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public User findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "사용자 " + id + "을(를) 찾을 수 없습니다."));
    }

    public User create(UserRequest request) {
        String email = request.email().trim();
        requireUnusedEmail(email);
        return repository.save(new User(
                request.name().trim(),
                email,
                blankToNull(request.phone()),
                parseGrade(request.grade()),
                blankToNull(request.jobTitle())));
    }

    public User update(Long id, UserUpdateRequest request) {
        User user = findById(id);
        if (request.name() != null) {
            user.setName(request.name().trim());
        }
        if (request.email() != null) {
            String email = request.email().trim();
            if (!email.equals(user.getEmail())) {
                requireUnusedEmail(email);
                user.setEmail(email);
            }
        }
        if (request.phone() != null) {
            user.setPhone(blankToNull(request.phone()));
        }
        if (request.grade() != null) {
            user.setGrade(parseGrade(request.grade()));
        }
        if (request.jobTitle() != null) {
            user.setJobTitle(blankToNull(request.jobTitle()));
        }
        return user; // Saved automatically when the transaction ends
    }

    public void delete(Long id) {
        repository.delete(findById(id));
    }

    private void requireUnusedEmail(String email) {
        if (repository.existsByEmail(email)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "이미 등록된 이메일입니다: " + email);
        }
    }

    /** "" or null means no grade; an unknown code is a 400. */
    private static JobGrade parseGrade(String code) {
        String value = blankToNull(code);
        if (value == null) {
            return null;
        }
        return JobGrade.fromCode(value).orElseThrow(() -> new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "알 수 없는 직급입니다: " + value));
    }

    private static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
