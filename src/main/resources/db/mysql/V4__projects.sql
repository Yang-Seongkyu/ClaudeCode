-- 프로젝트 (projects) and who works on them (project_assignments).
-- type: SI or SM. status: PLANNED, IN_PROGRESS, ON_HOLD, COMPLETED.
-- An assignment carries the per-project role (PM or MEMBER), on-site (상주, SI only),
-- allocation percent (투입률) and its own period. A null end date means open-ended.
-- Rules such as "on-site SI blocks other assignments" live in ProjectService.

CREATE TABLE projects (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    type        VARCHAR(10)  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    start_date  DATE         NOT NULL,
    end_date    DATE,
    description VARCHAR(500),
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT uk_projects_name UNIQUE (name)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE TABLE project_assignments (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id BIGINT       NOT NULL,
    user_id    BIGINT       NOT NULL,
    role       VARCHAR(20)  NOT NULL,
    on_site    BOOLEAN      DEFAULT FALSE NOT NULL,
    allocation INT          NOT NULL,
    start_date DATE         NOT NULL,
    end_date   DATE,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_assignments_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_assignments_user FOREIGN KEY (user_id) REFERENCES users (id)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE INDEX ix_assignments_user ON project_assignments (user_id);
CREATE INDEX ix_assignments_project ON project_assignments (project_id);
