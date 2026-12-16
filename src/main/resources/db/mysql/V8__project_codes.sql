-- 프로젝트 번호 (projects.code), such as 2027-SM-001: start year, type, then a 3-digit sequence per year
-- and type. Given once when the project is created and never changed. A new SM term is a new project,
-- so it gets its own number. Existing projects are numbered here in id order.
ALTER TABLE projects ADD COLUMN code VARCHAR(20);

UPDATE projects p
JOIN (
    SELECT id, CONCAT(YEAR(start_date), '-', type, '-',
                      LPAD(ROW_NUMBER() OVER (PARTITION BY YEAR(start_date), type ORDER BY id), 3, '0')) AS code
    FROM projects
) n ON n.id = p.id
SET p.code = n.code;

ALTER TABLE projects MODIFY COLUMN code VARCHAR(20) NOT NULL;
ALTER TABLE projects ADD CONSTRAINT uk_projects_code UNIQUE (code);
