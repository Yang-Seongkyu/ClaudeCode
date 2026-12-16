-- Who created each project. A 팀장 may edit only the projects they created; admins edit all.
-- Projects made before this column have no creator, so only admins can edit them.
ALTER TABLE projects ADD COLUMN created_by BIGINT;
ALTER TABLE projects ADD CONSTRAINT fk_projects_created_by FOREIGN KEY (created_by) REFERENCES users (id);
