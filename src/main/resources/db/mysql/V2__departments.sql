-- 부서 (departments) with an optional parent and a 팀장 (leader),
-- plus each user's department and an admin flag.
-- 팀장 and PM are not job grades: the leader lives here, PM on a project assignment (later).

CREATE TABLE departments (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(50)  NOT NULL,
    parent_id  BIGINT,
    leader_id  BIGINT,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_departments_name UNIQUE (name),
    CONSTRAINT fk_departments_parent FOREIGN KEY (parent_id) REFERENCES departments (id),
    CONSTRAINT fk_departments_leader FOREIGN KEY (leader_id) REFERENCES users (id)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

ALTER TABLE users ADD COLUMN department_id BIGINT;
ALTER TABLE users ADD COLUMN is_admin BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id);
