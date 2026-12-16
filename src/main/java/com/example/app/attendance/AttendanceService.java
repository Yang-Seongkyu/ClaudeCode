package com.example.app.attendance;

import com.example.app.attendance.AttendanceViews.Board;
import com.example.app.attendance.AttendanceViews.BoardRow;
import com.example.app.attendance.AttendanceViews.Cell;
import com.example.app.attendance.AttendanceViews.Day;
import com.example.app.attendance.AttendanceViews.DayHeader;
import com.example.app.department.Department;
import com.example.app.department.DepartmentRepository;
import com.example.app.user.User;
import com.example.app.user.UserRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 근태 rules (fixed schedule 09:00–18:00, server time Asia/Seoul):
 *
 * <ul>
 *   <li>Check-in after 09:00 (09:00:59 still counts as 09:00) is 지각; check-out before 18:00 is 조퇴.
 *   <li>A past work day with no check-in is 결근; with check-in but no check-out it is 퇴근 기록 없음.
 *   <li>Weekends and holidays are not work days; working on one is 휴일근무, never 지각 or 조퇴. Adding or
 *       removing a holiday re-judges records already on that date. An admin can mark a day as 휴가, which
 *       turns 결근 or 지각 on a past day into 휴가.
 *   <li>Recorded times change only through a correction request (one pending per day, reason required).
 *       An employee's request is decided by their 팀장 or an admin; an admin's request by another admin,
 *       or by that admin themself when they are the only one (approver_id then equals requester_id).
 *       Nobody else decides their own request. While no admin exists, anyone but the requester may decide.
 * </ul>
 */
@Service
@Transactional
public class AttendanceService {

    static final LocalTime START = LocalTime.of(9, 0);
    static final LocalTime END = LocalTime.of(18, 0);

    private final AttendanceRecordRepository records;
    private final AttendanceCorrectionRepository corrections;
    private final HolidayRepository holidays;
    private final UserRepository users;
    private final DepartmentRepository departments;
    private final WorkClock clock;

    public AttendanceService(AttendanceRecordRepository records, AttendanceCorrectionRepository corrections,
            HolidayRepository holidays, UserRepository users, DepartmentRepository departments, WorkClock clock) {
        this.records = records;
        this.corrections = corrections;
        this.holidays = holidays;
        this.users = users;
        this.departments = departments;
        this.clock = clock;
    }

    // ----- check-in / check-out -----

    public Day checkIn(Long userId) {
        requireUser(userId);
        LocalDate today = clock.today();
        AttendanceRecord record = records.findByUserIdAndWorkDate(userId, today)
                .orElseGet(() -> new AttendanceRecord(userId, today));
        if (record.getCheckIn() != null) {
            throw conflict("오늘은 이미 " + record.getCheckIn() + "에 출근했습니다.");
        }
        record.setCheckIn(clock.now().toLocalTime().truncatedTo(ChronoUnit.SECONDS));
        save(record);
        return day(today, record);
    }

    public Day checkOut(Long userId) {
        requireUser(userId);
        LocalDate today = clock.today();
        AttendanceRecord record = records.findByUserIdAndWorkDate(userId, today)
                .filter(r -> r.getCheckIn() != null)
                .orElseThrow(() -> conflict("오늘 출근 기록이 없습니다. 먼저 출근을 눌러 주세요."));
        if (record.getCheckOut() != null) {
            throw conflict("오늘은 이미 " + record.getCheckOut() + "에 퇴근했습니다. 바꾸려면 정정 요청을 해 주세요.");
        }
        record.setCheckOut(clock.now().toLocalTime().truncatedTo(ChronoUnit.SECONDS));
        save(record);
        return day(today, record);
    }

    // ----- views -----

    @Transactional(readOnly = true)
    public Day today(Long userId) {
        requireUser(userId);
        LocalDate today = clock.today();
        return day(today, records.findByUserIdAndWorkDate(userId, today).orElse(null));
    }

    @Transactional(readOnly = true)
    public List<Day> month(Long userId, String month) {
        requireUser(userId);
        YearMonth ym = parseMonth(month);
        Map<LocalDate, AttendanceRecord> byDate = records
                .findByUserIdAndWorkDateBetween(userId, ym.atDay(1), ym.atEndOfMonth()).stream()
                .collect(Collectors.toMap(AttendanceRecord::getWorkDate, Function.identity()));
        Map<LocalDate, String> holidayNames = holidayNames(ym);
        Map<Long, AttendanceCorrection> pending = pendingByRecord(new ArrayList<>(byDate.values()));
        List<Day> days = new ArrayList<>();
        for (LocalDate d = ym.atDay(1); !d.isAfter(ym.atEndOfMonth()); d = d.plusDays(1)) {
            days.add(day(d, byDate.get(d), holidayNames, pending));
        }
        return days;
    }

    @Transactional(readOnly = true)
    public Board board(String month, Long departmentId) {
        YearMonth ym = parseMonth(month);
        Map<LocalDate, String> holidayNames = holidayNames(ym);
        List<User> people = users.findAll(Sort.by("id")).stream()
                .filter(u -> departmentId == null || departmentId.equals(u.getDepartmentId()))
                .toList();
        Map<Long, Map<LocalDate, AttendanceRecord>> byUser = records
                .findByWorkDateBetween(ym.atDay(1), ym.atEndOfMonth()).stream()
                .collect(Collectors.groupingBy(AttendanceRecord::getUserId,
                        Collectors.toMap(AttendanceRecord::getWorkDate, Function.identity())));
        List<DayHeader> headers = new ArrayList<>();
        for (LocalDate d = ym.atDay(1); !d.isAfter(ym.atEndOfMonth()); d = d.plusDays(1)) {
            headers.add(new DayHeader(d, isWorkday(d, holidayNames), holidayNames.get(d)));
        }
        List<BoardRow> rows = new ArrayList<>();
        for (User u : people) {
            Map<LocalDate, AttendanceRecord> mine = byUser.getOrDefault(u.getId(), Map.of());
            List<Cell> cells = new ArrayList<>();
            for (DayHeader h : headers) {
                AttendanceRecord r = mine.get(h.date());
                AttendanceStatus s = statusOf(r, h.date(), h.workday());
                cells.add(new Cell(s, s == null ? null : s.label(),
                        r == null ? null : r.getCheckIn(), r == null ? null : r.getCheckOut()));
            }
            rows.add(new BoardRow(u.getId(), u.getName(), u.getDepartmentId(), cells));
        }
        return new Board(ym.toString(), headers, rows);
    }

    // ----- vacation -----

    public Day setVacation(AttendanceRequests.Vacation request) {
        requireUser(request.userId());
        User actor = requireUser(request.actorId());
        if (!actor.isAdmin() && adminExists()) {
            throw forbidden("휴가 지정은 관리자만 할 수 있습니다.");
        }
        AttendanceRecord record = records.findByUserIdAndWorkDate(request.userId(), request.workDate())
                .orElseGet(() -> new AttendanceRecord(request.userId(), request.workDate()));
        record.setVacation(request.vacation());
        save(record);
        return day(request.workDate(), record);
    }

    // ----- corrections -----

    public AttendanceViews.Correction requestCorrection(AttendanceRequests.Correction request) {
        requireUser(request.userId());
        LocalDate date = request.workDate();
        if (date.isAfter(clock.today())) {
            throw badRequest("앞으로의 날짜는 정정 요청할 수 없습니다.");
        }
        if (request.newCheckIn() == null && request.newCheckOut() == null) {
            throw badRequest("바꿀 출근 또는 퇴근 시각을 입력해 주세요.");
        }
        AttendanceRecord record = records.findByUserIdAndWorkDate(request.userId(), date)
                .orElseGet(() -> save(new AttendanceRecord(request.userId(), date)));
        requireOrder(merge(request.newCheckIn(), record.getCheckIn()), merge(request.newCheckOut(), record.getCheckOut()));
        if (record.getId() != null && corrections.existsByAttendanceIdAndStatus(record.getId(), CorrectionStatus.REQUESTED)) {
            throw conflict("이 날짜에는 처리를 기다리는 정정 요청이 이미 있습니다.");
        }
        AttendanceCorrection saved = corrections.save(new AttendanceCorrection(record.getId(), request.userId(),
                request.newCheckIn(), request.newCheckOut(), request.reason().trim(), clock.now()));
        return view(saved, record);
    }

    @Transactional(readOnly = true)
    public List<AttendanceViews.Correction> listCorrections(CorrectionStatus status, Long requesterId,
            Long departmentId) {
        Map<Long, User> people = users.findAll().stream().collect(Collectors.toMap(User::getId, Function.identity()));
        Map<Long, AttendanceRecord> recordsById = new java.util.HashMap<>();
        return corrections.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .filter(c -> status == null || c.getStatus() == status)
                .filter(c -> requesterId == null || requesterId.equals(c.getRequesterId()))
                .filter(c -> departmentId == null || Objects.equals(departmentId,
                        people.containsKey(c.getRequesterId()) ? people.get(c.getRequesterId()).getDepartmentId() : null))
                .map(c -> view(c, recordsById.computeIfAbsent(c.getAttendanceId(),
                        id -> records.findById(id).orElse(null))))
                .toList();
    }

    public AttendanceViews.Correction approve(Long id, AttendanceRequests.Decision decision) {
        AttendanceCorrection c = pendingCorrection(id);
        requireApprover(c, decision.approverId());
        AttendanceRecord record = records.findById(c.getAttendanceId()).orElseThrow();
        LocalTime in = merge(c.getNewCheckIn(), record.getCheckIn());
        LocalTime out = merge(c.getNewCheckOut(), record.getCheckOut());
        requireOrder(in, out);
        // Keep the old times in the view of this request: build it before changing the record.
        c.decide(CorrectionStatus.APPROVED, decision.approverId(), null, clock.now());
        AttendanceViews.Correction before = view(c, record);
        record.setCheckIn(in);
        record.setCheckOut(out);
        save(record);
        return before;
    }

    public AttendanceViews.Correction reject(Long id, AttendanceRequests.Decision decision) {
        AttendanceCorrection c = pendingCorrection(id);
        requireApprover(c, decision.approverId());
        String reason = decision.reason() == null || decision.reason().isBlank() ? null : decision.reason().trim();
        c.decide(CorrectionStatus.REJECTED, decision.approverId(), reason, clock.now());
        return view(c, records.findById(c.getAttendanceId()).orElse(null));
    }

    // ----- holidays -----

    @Transactional(readOnly = true)
    public List<Holiday> holidaysOf(Integer year) {
        if (year == null) return holidays.findAll(Sort.by("date"));
        return holidays.findByDateBetweenOrderByDate(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    public Holiday addHoliday(AttendanceRequests.NewHoliday request) {
        if (holidays.existsById(request.date())) {
            throw conflict(request.date() + "은(는) 이미 공휴일로 등록되어 있습니다.");
        }
        Holiday saved = holidays.save(new Holiday(request.date(), request.name().trim()));
        holidays.flush();
        rejudge(request.date());
        return saved;
    }

    /** Recomputes the stored status of every record on a date, after that date became or stopped being a holiday. */
    private void rejudge(LocalDate date) {
        records.findByWorkDateBetween(date, date).forEach(this::save);
    }

    public void deleteHoliday(LocalDate date) {
        if (!holidays.existsById(date)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, date + "은(는) 공휴일이 아닙니다.");
        }
        holidays.deleteById(date);
        holidays.flush();
        rejudge(date);
    }

    // ----- rules -----

    /** The status of a day; null when there is nothing to judge yet. */
    AttendanceStatus statusOf(AttendanceRecord r, LocalDate date, boolean workday) {
        LocalDate today = clock.today();
        if (r != null && r.isVacation()) return AttendanceStatus.VACATION;
        if (r == null || r.getCheckIn() == null) {
            return workday && date.isBefore(today) ? AttendanceStatus.ABSENT : null;
        }
        if (r.getCheckOut() == null) {
            return date.isBefore(today) ? AttendanceStatus.MISSING_CHECK_OUT : AttendanceStatus.WORKING;
        }
        if (!workday) return AttendanceStatus.HOLIDAY_WORK; // weekend or holiday: never 지각·조퇴
        boolean late = isLate(r.getCheckIn());
        boolean early = r.getCheckOut().isBefore(END);
        if (late && early) return AttendanceStatus.LATE_EARLY_LEAVE;
        if (late) return AttendanceStatus.LATE;
        if (early) return AttendanceStatus.EARLY_LEAVE;
        return AttendanceStatus.NORMAL;
    }

    private AttendanceRecord save(AttendanceRecord record) {
        AttendanceStatus s = statusOf(record, record.getWorkDate(),
                isWorkday(record.getWorkDate(), Map.of()) && !holidays.existsById(record.getWorkDate()));
        record.setStatus(s == null ? AttendanceStatus.ABSENT : s);
        return records.save(record);
    }

    private Day day(LocalDate date, AttendanceRecord record) {
        YearMonth ym = YearMonth.from(date);
        List<AttendanceRecord> list = record == null ? List.of() : List.of(record);
        return day(date, record, holidayNames(ym), pendingByRecord(list));
    }

    private Day day(LocalDate date, AttendanceRecord r, Map<LocalDate, String> holidayNames,
            Map<Long, AttendanceCorrection> pending) {
        boolean workday = isWorkday(date, holidayNames);
        AttendanceStatus s = statusOf(r, date, workday);
        AttendanceCorrection p = r == null || r.getId() == null ? null : pending.get(r.getId());
        return new Day(date, workday, holidayNames.get(date), r == null ? null : r.getId(),
                r == null ? null : r.getCheckIn(), r == null ? null : r.getCheckOut(),
                s, s == null ? null : s.label(), p == null ? null : view(p, r));
    }

    private static boolean isWorkday(LocalDate date, Map<LocalDate, String> holidayNames) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY && !holidayNames.containsKey(date);
    }

    private Map<LocalDate, String> holidayNames(YearMonth ym) {
        return holidays.findByDateBetweenOrderByDate(ym.atDay(1), ym.atEndOfMonth()).stream()
                .collect(Collectors.toMap(Holiday::getDate, Holiday::getName));
    }

    private Map<Long, AttendanceCorrection> pendingByRecord(List<AttendanceRecord> list) {
        List<Long> ids = list.stream().map(AttendanceRecord::getId).filter(Objects::nonNull).toList();
        if (ids.isEmpty()) return Map.of();
        return corrections.findByAttendanceIdIn(ids).stream()
                .filter(c -> c.getStatus() == CorrectionStatus.REQUESTED)
                .collect(Collectors.toMap(AttendanceCorrection::getAttendanceId, Function.identity(), (a, b) -> a));
    }

    private AttendanceViews.Correction view(AttendanceCorrection c, AttendanceRecord r) {
        User requester = users.findById(c.getRequesterId()).orElse(null);
        return new AttendanceViews.Correction(c.getId(), c.getRequesterId(),
                requester == null ? null : requester.getName(),
                requester == null ? null : requester.getDepartmentId(),
                r == null ? null : r.getWorkDate(),
                r == null ? null : r.getCheckIn(), r == null ? null : r.getCheckOut(),
                c.getNewCheckIn(), c.getNewCheckOut(), c.getReason(), c.getStatus(), c.getStatus().label(),
                c.getApproverId(), c.getRequesterId().equals(c.getApproverId()),
                c.getRejectReason(), c.getDecidedAt(), c.getCreatedAt());
    }

    private AttendanceCorrection pendingCorrection(Long id) {
        AttendanceCorrection c = corrections.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "정정 요청 " + id + "을(를) 찾을 수 없습니다."));
        if (c.getStatus() != CorrectionStatus.REQUESTED) {
            throw conflict("이미 " + c.getStatus().label() + "된 요청입니다.");
        }
        return c;
    }

    /** See the class comment for who may decide a request. */
    private void requireApprover(AttendanceCorrection c, Long approverId) {
        User approver = requireUser(approverId);
        String refusal = refusal(c, approver, users.findAll(), departments.findAll());
        if (refusal != null) throw forbidden(refusal);
    }

    /** Why approver may not decide c, or null when they may. people and depts are every user and department. */
    private static String refusal(AttendanceCorrection c, User approver, List<User> people, List<Department> depts) {
        Long approverId = approver.getId();
        long admins = people.stream().filter(User::isAdmin).count();
        User requester = people.stream().filter(u -> u.getId().equals(c.getRequesterId())).findFirst().orElse(null);
        if (approverId.equals(c.getRequesterId())) {
            if (approver.isAdmin() && admins == 1) return null; // the only admin decides their own, on record
            return "본인의 정정 요청은 처리할 수 없습니다.";
        }
        if (admins == 0 || approver.isAdmin()) return null;
        if (requester != null && requester.isAdmin()) {
            return "관리자의 정정 요청은 다른 관리자만 처리할 수 있습니다.";
        }
        Long deptId = requester == null ? null : requester.getDepartmentId();
        boolean leader = deptId != null && depts.stream()
                .anyMatch(d -> d.getId().equals(deptId) && approverId.equals(d.getLeaderId()));
        return leader ? null : "정정 요청은 요청한 직원의 팀장이나 관리자만 처리할 수 있습니다.";
    }

    // ----- for the 내 홈 page -----

    /** Pending requests the viewer may decide, oldest first. */
    @Transactional(readOnly = true)
    public List<AttendanceViews.Correction> decidableBy(Long viewerId) {
        User viewer = requireUser(viewerId);
        List<User> people = users.findAll();
        List<Department> depts = departments.findAll();
        return corrections.findAll(Sort.by("createdAt", "id")).stream()
                .filter(c -> c.getStatus() == CorrectionStatus.REQUESTED)
                .filter(c -> refusal(c, viewer, people, depts) == null)
                .map(c -> view(c, records.findById(c.getAttendanceId()).orElse(null)))
                .toList();
    }

    /** One day of one user, as in the month view. */
    @Transactional(readOnly = true)
    public Day dayOf(Long userId, LocalDate date) {
        requireUser(userId);
        return day(date, records.findByUserIdAndWorkDate(userId, date).orElse(null));
    }

    /** True on weekdays that are not holidays. */
    @Transactional(readOnly = true)
    public boolean isWorkday(LocalDate date) {
        return isWorkday(date, Map.of()) && !holidays.existsById(date);
    }

    /** The latest work day before date, looking back at most 31 days; null if none. */
    @Transactional(readOnly = true)
    public LocalDate previousWorkday(LocalDate date) {
        for (LocalDate d = date.minusDays(1); !d.isBefore(date.minusDays(31)); d = d.minusDays(1)) {
            if (isWorkday(d)) return d;
        }
        return null;
    }

    /** Work days after from, up to and including to: a request made on a Friday is 1 on Monday. */
    @Transactional(readOnly = true)
    public int workdaysAfter(LocalDate from, LocalDate to) {
        if (!to.isAfter(from)) return 0;
        java.util.Set<LocalDate> off = holidays.findByDateBetweenOrderByDate(from.plusDays(1), to).stream()
                .map(Holiday::getDate).collect(Collectors.toSet());
        int n = 0;
        for (LocalDate d = from.plusDays(1); !d.isAfter(to); d = d.plusDays(1)) {
            if (isWorkday(d, Map.of()) && !off.contains(d)) n++;
        }
        return n;
    }

    /** 지각 rule for a check-in time: after 09:00, where 09:00:59 still counts as 09:00. */
    public static boolean isLate(LocalTime checkIn) {
        return checkIn != null && checkIn.truncatedTo(ChronoUnit.MINUTES).isAfter(START);
    }

    private boolean adminExists() {
        return users.findAll().stream().anyMatch(User::isAdmin);
    }

    private User requireUser(Long id) {
        return users.findById(id).orElseThrow(() -> badRequest("직원 " + id + "을(를) 찾을 수 없습니다."));
    }

    private static void requireOrder(LocalTime in, LocalTime out) {
        if (in == null && out != null) {
            throw badRequest("출근 시각 없이 퇴근 시각만 정할 수 없습니다. 출근 시각도 함께 입력해 주세요.");
        }
        if (in != null && out != null && !in.isBefore(out)) {
            throw badRequest("출근 시각은 퇴근 시각보다 빨라야 합니다.");
        }
    }

    private static LocalTime merge(LocalTime changed, LocalTime current) {
        return changed != null ? changed : current;
    }

    private static YearMonth parseMonth(String month) {
        try {
            return YearMonth.parse(month);
        } catch (DateTimeParseException | NullPointerException e) {
            throw badRequest("월은 2027-01 같은 형식으로 입력해 주세요.");
        }
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException forbidden(String message) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

}
