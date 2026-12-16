-- 근태 (attendance): one row per user per day, correction requests, and holidays.
-- Times are server time in Asia/Seoul. status is recomputed by AttendanceService on every change
-- (NORMAL, LATE, EARLY_LEAVE, WORKING, MISSING_CHECK_OUT, ABSENT, VACATION).
-- work_type is reserved for remote work later; the MVP only uses OFFICE.

CREATE TABLE attendance_records (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    work_date  DATE         NOT NULL,
    check_in   TIME,
    check_out  TIME,
    status     VARCHAR(20)  NOT NULL,
    vacation   BOOLEAN      DEFAULT FALSE NOT NULL,
    work_type  VARCHAR(20)  DEFAULT 'OFFICE' NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_attendance_user_date UNIQUE (user_id, work_date),
    CONSTRAINT fk_attendance_user FOREIGN KEY (user_id) REFERENCES users (id)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE TABLE attendance_corrections (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    attendance_id BIGINT       NOT NULL,
    requester_id  BIGINT       NOT NULL,
    new_check_in  TIME,
    new_check_out TIME,
    reason        VARCHAR(200) NOT NULL,
    status        VARCHAR(20)  NOT NULL,
    approver_id   BIGINT,
    reject_reason VARCHAR(200),
    decided_at    DATETIME(6),
    created_at    DATETIME(6) NOT NULL,
    CONSTRAINT fk_corrections_attendance FOREIGN KEY (attendance_id) REFERENCES attendance_records (id),
    CONSTRAINT fk_corrections_requester FOREIGN KEY (requester_id) REFERENCES users (id),
    CONSTRAINT fk_corrections_approver FOREIGN KEY (approver_id) REFERENCES users (id)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE TABLE holidays (
    holiday_date DATE        NOT NULL PRIMARY KEY,
    name         VARCHAR(50) NOT NULL
);
