package com.example.app.user;

import com.example.app.attendance.AttendanceController;
import com.example.app.customer.CustomerController;
import com.example.app.dashboard.DashboardController;
import com.example.app.department.DepartmentController;
import com.example.app.project.ProjectController;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Turns errors from {@link UserController} into JSON problem details with a readable "detail",
 * so the web page can show the server's message. Applies to the user, department, project, attendance, customer/contract and dashboard APIs.
 *
 * <pre>
 * {"status": 409, "title": "Conflict", "detail": "이미 등록된 이메일입니다: a@b.com"}
 * {"status": 400, "title": "Bad Request", "detail": "이름을 입력해 주세요.", "errors": {"name": "이름을 입력해 주세요."}}
 * </pre>
 */
@RestControllerAdvice(assignableTypes = {UserController.class, DepartmentController.class, ProjectController.class,
        AttendanceController.class, CustomerController.class, DashboardController.class})
public class UserApiExceptionHandler {

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleStatus(ResponseStatusException e) {
        return ProblemDetail.forStatusAndDetail(e.getStatusCode(), e.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleInvalid(MethodArgumentNotValidException e) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : e.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, String.join(" ", errors.values()));
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleUnreadable(HttpMessageNotReadableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "요청 본문(JSON)을 읽을 수 없습니다.");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "'" + e.getName() + "' 값이 올바르지 않습니다.");
    }

    @ExceptionHandler(org.springframework.web.bind.MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingParam(org.springframework.web.bind.MissingServletRequestParameterException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "'" + e.getParameterName() + "' 값이 필요합니다.");
    }

    /** Safety net: a unique or foreign key constraint can still fire if two requests race. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleIntegrity(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "데이터 제약 조건에 맞지 않습니다. 같은 값이 이미 있거나 다른 데이터가 참조하고 있을 수 있습니다.");
    }
}
