-- Every project now has an end date (user decision, 2026-12-16), and so does every assignment.
-- A project without one gets the latest end of its contracts (하자보수 left out) and assignments;
-- with none of those, one year from its start (start + 1 year - 1 day). It never ends before its latest
-- assignment starts.
-- GREATEST is NULL when any argument is NULL, so every argument is made non-NULL first
-- (DATE '1900-01-01' stands for "none").
-- An open-ended assignment then ends with its project.

UPDATE projects p SET end_date = GREATEST(
    p.start_date,
    COALESCE(
        NULLIF(GREATEST(
            COALESCE((SELECT MAX(c.end_date) FROM contracts c WHERE c.project_id = p.id AND c.kind <> 'WARRANTY'),
                     DATE '1900-01-01'),
            COALESCE((SELECT MAX(a.end_date) FROM project_assignments a WHERE a.project_id = p.id),
                     DATE '1900-01-01')),
            DATE '1900-01-01'),
        DATE_SUB(DATE_ADD(p.start_date, INTERVAL 1 YEAR), INTERVAL 1 DAY)),
    COALESCE((SELECT MAX(a.start_date) FROM project_assignments a WHERE a.project_id = p.id), p.start_date))
WHERE p.end_date IS NULL;

UPDATE project_assignments a SET end_date = (SELECT p.end_date FROM projects p WHERE p.id = a.project_id)
WHERE a.end_date IS NULL;

ALTER TABLE projects MODIFY COLUMN end_date DATE NOT NULL;
ALTER TABLE project_assignments MODIFY COLUMN end_date DATE NOT NULL;

-- 사내 프로젝트 (internal work for 회색갈기SW itself) has no customer and a 0원 contract. Every project is
-- created with at least one contract (협의 중 is enough for a customer project). Existing projects stay as
-- they are (not internal); one without a contract shows "계약 미입력" until someone adds it.
ALTER TABLE projects ADD COLUMN internal BOOLEAN DEFAULT FALSE NOT NULL;
