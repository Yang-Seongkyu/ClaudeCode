package com.example.app.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.app.attendance.AttendanceCorrectionRepository;
import com.example.app.attendance.AttendanceRecord;
import com.example.app.attendance.AttendanceRecordRepository;
import com.example.app.attendance.AttendanceStatus;
import com.example.app.attendance.CorrectionStatus;
import com.example.app.department.DepartmentRepository;
import com.example.app.project.AssignmentRequest;
import com.example.app.project.Project;
import com.example.app.project.ProjectAssignmentRepository;
import com.example.app.project.ProjectRepository;
import com.example.app.project.ProjectService;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;

/** Runs the app with app.demo-data=true on its own in-memory database, so other tests' data is untouched. */
@SpringBootTest(properties = {
        "app.demo-data=true",
        "spring.datasource.url=jdbc:h2:mem:demodb;DB_CLOSE_DELAY=-1"})
class DemoDataSeederTest {

    @Autowired private DemoDataSeeder seeder;
    @Autowired private UserRepository users;
    @Autowired private DepartmentRepository departments;
    @Autowired private ProjectRepository projects;
    @Autowired private ProjectAssignmentRepository assignments;
    @Autowired private ProjectService projectService;
    @Autowired private AttendanceRecordRepository records;
    @Autowired private AttendanceCorrectionRepository corrections;

    @Test
    void seedsTheCompanyOnStartupAndOnlyOnce() {
        assertThat(users.count()).isEqualTo(15);
        assertThat(departments.findAll()).hasSize(3).allSatisfy(d -> assertThat(d.getLeaderId()).isNotNull());
        assertThat(users.findAll()).filteredOn(User::isAdmin).extracting(User::getName).containsExactly("클리프");
        assertThat(projects.count()).isEqualTo(4);
        assertThat(assignments.count()).isEqualTo(15);

        assertThat(seeder.seed()).isFalse();
        assertThat(users.count()).isEqualTo(15);
    }

    @Test
    void attendanceShowsEveryKindOfDay() {
        Set<AttendanceStatus> statuses = records.findAll().stream().map(AttendanceRecord::getStatus)
                .collect(Collectors.toSet());
        assertThat(statuses).contains(AttendanceStatus.NORMAL, AttendanceStatus.LATE, AttendanceStatus.EARLY_LEAVE,
                AttendanceStatus.VACATION, AttendanceStatus.MISSING_CHECK_OUT, AttendanceStatus.HOLIDAY_WORK);

        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        long naira = records.findAll().stream().filter(r -> r.getUserId().equals(id.get("나이라"))).count();
        long carl = records.findAll().stream().filter(r -> r.getUserId().equals(id.get("칼"))).count();
        assertThat(carl).as("칼 has one 결근 day with no record").isEqualTo(naira - 1);

        assertThat(corrections.findAll()).extracting(c -> c.getStatus())
                .containsExactlyInAnyOrder(CorrectionStatus.APPROVED, CorrectionStatus.REQUESTED);
    }

    @Test
    void onSiteTeamCannotJoinAnotherProject() {
        Map<String, Long> id = users.findAll().stream().collect(Collectors.toMap(User::getName, User::getId));
        Map<String, Project> byName = projects.findAll().stream()
                .collect(Collectors.toMap(Project::getName, Function.identity()));
        Project erp = byName.get("ERP 유지보수");
        assertThatThrownBy(() -> projectService.assign(erp.getId(), new AssignmentRequest(id.get("나이라"), null,
                false, 10, erp.getStartDate(), erp.getEndDate())))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("상주");
    }
}
