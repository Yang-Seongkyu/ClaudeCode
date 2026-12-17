package com.example.app.dashboard;

import java.time.LocalDate;
import java.util.List;

/** JSON shapes returned by the 투입 현황 dashboard API. */
public final class DashboardViews {

    private DashboardViews() {
    }

    /** Who is asking and how much they may see: ADMIN, LEADER (팀장) or PM. */
    public record Viewer(Long userId, String role) {
    }

    public record Summary(LocalDate date, String month, int inProgressSi, int inProgressSm, int inProgressInternal,
            Integer averageAllocation, int idle, int endingSoon, int endingSoonWithoutNext, int overloaded,
            Viewer viewer) {
    }

    /** One assignment as seen inside a month cell, the availability search or "my schedule". */
    public record AssignmentBrief(Long assignmentId, Long projectId, String projectCode, String projectName,
            String role, boolean onSite, int allocation, LocalDate startDate, LocalDate endDate) {
    }

    /**
     * One person in one month. {@code average} is the mean 일 투입률 over the month's business days (weekdays
     * that are not holidays), {@code peak} the highest of those days; both null for a month without business days.
     */
    public record MonthCell(String month, Integer average, Integer peak, int assignedDays, int businessDays,
            boolean onSite, List<AssignmentBrief> assignments) {
    }

    public record PersonRow(Long userId, String name, String grade, String gradeLabel, Long departmentId,
            String departmentName, int todayAllocation, List<MonthCell> months) {
    }

    public record AllocationTable(LocalDate date, List<String> months, List<PersonRow> people) {
    }

    public record NextAssignment(Long projectId, String projectCode, String projectName, LocalDate startDate,
            int allocation) {
    }

    public record EndingAssignment(Long assignmentId, Long userId, String userName, String departmentName,
            Long projectId, String projectCode, String projectName, String role, boolean onSite, int allocation,
            LocalDate endDate, long daysLeft, NextAssignment next, int remainingAllocation, boolean noNext,
            boolean pmGap) {
    }

    public record EndingList(LocalDate date, int withinDays, List<EndingAssignment> assignments) {
    }

    public record Candidate(Long userId, String name, String grade, String gradeLabel, String departmentName,
            int peak, int maxFree, int averageFree, boolean partlyShort, LocalDate freeFrom,
            List<AssignmentBrief> overlapping) {
    }

    public record Availability(LocalDate start, LocalDate end, int allocation, boolean onSite, boolean past,
            int businessDays, List<Candidate> candidates) {
    }

    public record ProjectRow(Long projectId, String code, String name, String type, boolean internal, String status,
            String statusLabel, LocalDate startDate, LocalDate endDate, int progress, String progressNote,
            int headcount, Long pmId, String pmName, double plannedManMonths, boolean onSite, boolean noPm,
            boolean nobodyAssigned, boolean endingSoon) {
    }

    public record ProjectList(LocalDate date, List<ProjectRow> projects) {
    }

    public record MySchedule(Long userId, String name, LocalDate date, List<MonthCell> months) {
    }

    /** A project shown in the timeline; {@code colorIndex} is stable for the range whatever the filter. */
    public record TimelineProject(Long projectId, String code, String name, String type, boolean internal,
            String status, LocalDate startDate, LocalDate endDate, int colorIndex) {
    }

    /**
     * One assignment as a bar from 투입일 to 철수일. {@code continuesBefore}/{@code continuesAfter} say the
     * assignment runs past the first or last shown month, so the bar is cut at that edge.
     */
    public record TimelineBar(Long assignmentId, Long projectId, String role, boolean onSite, int allocation,
            LocalDate startDate, LocalDate endDate, boolean continuesBefore, boolean continuesAfter) {
    }

    /** One person with at least one assignment in the shown months. {@code kind} is EMPLOYEE (외주 later). */
    public record TimelineRow(String kind, Long userId, String name, String grade, String gradeLabel,
            Long departmentId, String departmentName, List<TimelineBar> bars) {
    }

    public record Timeline(LocalDate date, List<String> months, Long projectId, List<TimelineProject> projects,
            List<TimelineRow> people) {
    }
}
