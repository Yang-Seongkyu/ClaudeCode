package com.example.app.dashboard;

import com.example.app.dashboard.DashboardViews.AllocationTable;
import com.example.app.dashboard.DashboardViews.Availability;
import com.example.app.dashboard.DashboardViews.EndingList;
import com.example.app.dashboard.DashboardViews.MySchedule;
import com.example.app.dashboard.DashboardViews.ProjectList;
import com.example.app.dashboard.DashboardViews.Summary;
import com.example.app.dashboard.DashboardViews.Timeline;
import java.time.LocalDate;
import java.time.YearMonth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 투입 현황 dashboard: read-only views over assignments. {@code viewerId} is the "현재 사용자"; only admins,
 * 팀장 and current PMs get an answer (403 otherwise). There is no login yet, so this is not real protection.
 */
@RestController
@RequestMapping("/dashboard")
public class DashboardController {

    private final DashboardService service;

    public DashboardController(DashboardService service) {
        this.service = service;
    }

    @GetMapping("/summary")
    public Summary summary(@RequestParam(required = false) Long viewerId) {
        return service.summary(viewerId);
    }

    /** People × months; {@code from} like 2027-01, defaults to last month; {@code months} defaults to 6. */
    @GetMapping("/allocations")
    public AllocationTable allocations(@RequestParam(required = false) Long viewerId,
            @RequestParam(required = false) YearMonth from, @RequestParam(required = false) Integer months,
            @RequestParam(required = false) Long departmentId) {
        return service.allocations(viewerId, from, months, departmentId);
    }

    @GetMapping("/ending-assignments")
    public EndingList ending(@RequestParam(required = false) Long viewerId,
            @RequestParam(required = false) Integer withinDays) {
        return service.ending(viewerId, withinDays);
    }

    @GetMapping("/availability")
    public Availability availability(@RequestParam(required = false) Long viewerId,
            @RequestParam(required = false) LocalDate start, @RequestParam(required = false) LocalDate end,
            @RequestParam(required = false) Integer allocation, @RequestParam(required = false) Boolean onSite,
            @RequestParam(required = false) Long departmentId, @RequestParam(required = false) String grade) {
        return service.availability(viewerId, start, end, allocation, onSite, departmentId, grade);
    }

    @GetMapping("/projects")
    public ProjectList projects(@RequestParam(required = false) Long viewerId) {
        return service.projectList(viewerId);
    }

    /**
     * 연간 프로젝트 보기: 12 months from {@code from} (like 2027-01, default 5 months before this month), people assigned in
     * them with one bar per assignment; {@code projectId} keeps only that project's people and bars.
     */
    @GetMapping("/timeline")
    public Timeline timeline(@RequestParam(required = false) Long viewerId,
            @RequestParam(required = false) YearMonth from, @RequestParam(required = false) Long projectId) {
        return service.timeline(viewerId, from, projectId);
    }

    /** One person's own months, for 내 근태. Open to everyone. */
    @GetMapping("/my-schedule")
    public MySchedule mySchedule(@RequestParam(required = false) Long userId,
            @RequestParam(required = false) YearMonth from, @RequestParam(required = false) Integer months) {
        return service.mySchedule(userId, from, months);
    }
}
