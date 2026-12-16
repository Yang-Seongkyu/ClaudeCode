package com.example.app.attendance;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for 근태 (attendance). Times are server time in Asia/Seoul.
 *
 * <pre>
 * POST /attendance/check-in                {"userId": 3}       출근 (now)
 * POST /attendance/check-out               {"userId": 3}       퇴근 (now)
 * GET  /attendance/today?userId=3                              today's day
 * GET  /attendance?userId=3&amp;month=2027-01                      every day of a month for one user
 * GET  /attendance/board?month=2027-01&amp;departmentId=2          users × days (팀장·관리자 화면)
 * PUT  /attendance/vacation                {"actorId", "userId", "workDate", "vacation": true}
 * POST /attendance/corrections             {"userId", "workDate", "newCheckIn": "09:00", "newCheckOut", "reason"}
 * GET  /attendance/corrections?status=REQUESTED&amp;requesterId=&amp;departmentId=
 * POST /attendance/corrections/{id}/approve {"approverId"}
 * POST /attendance/corrections/{id}/reject  {"approverId", "reason"}
 * GET  /holidays?year=2027, POST /holidays {"date", "name"}, DELETE /holidays/{date}
 * </pre>
 *
 * Errors: 400 invalid input, 403 not allowed to decide, 404 unknown id, 409 already done or pending.
 */
@RestController
public class AttendanceController {

    private final AttendanceService service;

    public AttendanceController(AttendanceService service) {
        this.service = service;
    }

    @PostMapping("/attendance/check-in")
    public AttendanceViews.Day checkIn(@Valid @RequestBody AttendanceRequests.Punch request) {
        return service.checkIn(request.userId());
    }

    @PostMapping("/attendance/check-out")
    public AttendanceViews.Day checkOut(@Valid @RequestBody AttendanceRequests.Punch request) {
        return service.checkOut(request.userId());
    }

    @GetMapping("/attendance/today")
    public AttendanceViews.Day today(@RequestParam Long userId) {
        return service.today(userId);
    }

    @GetMapping("/attendance")
    public List<AttendanceViews.Day> month(@RequestParam Long userId, @RequestParam String month) {
        return service.month(userId, month);
    }

    @GetMapping("/attendance/board")
    public AttendanceViews.Board board(@RequestParam String month, @RequestParam(required = false) Long departmentId) {
        return service.board(month, departmentId);
    }

    @PutMapping("/attendance/vacation")
    public AttendanceViews.Day vacation(@Valid @RequestBody AttendanceRequests.Vacation request) {
        return service.setVacation(request);
    }

    @PostMapping("/attendance/corrections")
    @ResponseStatus(HttpStatus.CREATED)
    public AttendanceViews.Correction requestCorrection(@Valid @RequestBody AttendanceRequests.Correction request) {
        return service.requestCorrection(request);
    }

    @GetMapping("/attendance/corrections")
    public List<AttendanceViews.Correction> corrections(@RequestParam(required = false) CorrectionStatus status,
            @RequestParam(required = false) Long requesterId, @RequestParam(required = false) Long departmentId) {
        return service.listCorrections(status, requesterId, departmentId);
    }

    @PostMapping("/attendance/corrections/{id}/approve")
    public AttendanceViews.Correction approve(@PathVariable Long id,
            @Valid @RequestBody AttendanceRequests.Decision decision) {
        return service.approve(id, decision);
    }

    @PostMapping("/attendance/corrections/{id}/reject")
    public AttendanceViews.Correction reject(@PathVariable Long id,
            @Valid @RequestBody AttendanceRequests.Decision decision) {
        return service.reject(id, decision);
    }

    @GetMapping("/holidays")
    public List<Holiday> holidays(@RequestParam(required = false) Integer year) {
        return service.holidaysOf(year);
    }

    @PostMapping("/holidays")
    @ResponseStatus(HttpStatus.CREATED)
    public Holiday addHoliday(@Valid @RequestBody AttendanceRequests.NewHoliday request) {
        return service.addHoliday(request);
    }

    @DeleteMapping("/holidays/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteHoliday(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        service.deleteHoliday(date);
    }
}
