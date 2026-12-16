-- 프로젝트 번호 (projects.code), such as 2027-SM-001: start year, type, then a 3-digit sequence per year
-- and type. Given once when the project is created and never changed. A new SM term is a new project,
-- so it gets its own number. Existing projects are numbered here in id order.
ALTER TABLE projects ADD COLUMN code VARCHAR(20);

UPDATE projects p SET code = (
    SELECT n.code FROM (
        SELECT id, CAST(EXTRACT(YEAR FROM start_date) AS VARCHAR) || '-' || type || '-'
                   || LPAD(CAST(ROW_NUMBER() OVER (PARTITION BY EXTRACT(YEAR FROM start_date), type ORDER BY id)
                                AS VARCHAR), 3, '0') AS code
        FROM projects
    ) n WHERE n.id = p.id
);

ALTER TABLE projects ALTER COLUMN code SET NOT NULL;
ALTER TABLE projects ADD CONSTRAINT uk_projects_code UNIQUE (code);
