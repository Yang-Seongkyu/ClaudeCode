-- Bar color of a project (연간 프로젝트 보기), "#rrggbb". Optional: a new project without a chosen color gets
-- one of its type's colors (SI deep blue, SM light red). Older projects stay NULL and are shown in a stable
-- color of their type's family.
ALTER TABLE projects ADD COLUMN color VARCHAR(7);
