package com.example.app.home;

import com.example.app.attendance.AttendanceViews;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Response body of GET /home: everything the 내 홈 page shows for one person. */
public final class HomeViews {

    private HomeViews() {
    }

    public record Home(LocalDate date, LocalTime time, Me me, AttendanceViews.Day today, MissedCheckOut missedCheckOut,
            Projects projects, Approvals approvals, MonthSummary month, RoleAlerts roles) {
    }

    /** pm: PM on a planned or in-progress project, on an assignment not ended yet. leaderOf: departments led. */
    public record Me(Long id, String name, String grade, String gradeLabel, String jobTitle, Long departmentId,
            String departmentName, boolean admin, List<String> leaderOf, boolean pm) {
    }

    /** The latest work day before today had a check-in but no check-out. */
    public record MissedCheckOut(LocalDate date, boolean correctionPending) {
    }

    /** daysLeft: days from today to the end date; daysUntilStart: 0 for a running assignment. */
    public record ProjectItem(Long assignmentId, Long projectId, String code, String name, String type,
            boolean onSite, boolean internal, String status, String statusLabel, String role, int allocation,
            LocalDate startDate, LocalDate endDate, long daysLeft, long daysUntilStart, boolean endingSoon) {
    }

    /** current: covers today. upcoming: starts within 30 days. next: the first later one, when both are empty. */
    public record Projects(int totalAllocation, List<ProjectItem> current, List<ProjectItem> upcoming,
            ProjectItem next) {
    }

    /** A pending request the viewer may decide; businessDays counts work days since the request day. */
    public record Waiting(AttendanceViews.Correction correction, int businessDays, boolean overdue) {
    }

    /**
     * approver: the viewer is a 팀장 or an admin (or anyone while no admin exists), so the "처리할 것" column shows.
     * mine: own requests still pending, and decided ones from the last 7 days.
     */
    public record Approvals(boolean approver, int toDecideCount, int overdueCount, List<Waiting> toDecide,
            List<AttendanceViews.Correction> mine) {
    }

    /** This month up to today. */
    public record MonthSummary(String month, int normal, int late, int earlyLeave, int absent, int missingCheckOut,
            int vacation, int holidayWork, int pendingCorrections) {
    }

    /**
     * Today in a department the viewer leads. notYetIn is null on a day off or before 09:00; it leaves out people
     * on vacation and counts people with a pending request for today in correctionPending instead.
     */
    public record LeaderAlert(Long departmentId, String departmentName, boolean workday, int members, int checkedIn,
            int late, int onVacation, Integer notYetIn, int correctionPending, int undecided) {
    }

    public record PmAlert(Long projectId, String code, String name, int endingAssignments, boolean pmGap) {
    }

    /** expiringContracts: signed, ending within 30 days. Same badges as the projects page. */
    public record AdminAlert(int expiringContracts, int noSignedContract, int noContract) {
    }

    /** Each part is empty or null when the viewer does not have that role. */
    public record RoleAlerts(List<LeaderAlert> leader, List<PmAlert> pm, AdminAlert admin) {
    }
}
