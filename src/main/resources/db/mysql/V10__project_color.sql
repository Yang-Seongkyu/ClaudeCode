-- Bar color of a project (연간 프로젝트 보기), "#rrggbb". Optional: a new project without a chosen color gets
-- one of its type's colors (ProjectColors: SI 구축 deep blues/teals/greens, SM 유지보수 light reds/oranges/pinks).
ALTER TABLE projects ADD COLUMN color VARCHAR(7);

-- Existing projects get a color of their type's family, spread by id (user decision, 2026-12-18).
UPDATE projects SET color = CASE MOD(id, 8) WHEN 0 THEN '#f3a6a0' WHEN 1 THEN '#f5b07a' WHEN 2 THEN '#f2b8c6' WHEN 3 THEN '#f9cf8b' WHEN 4 THEN '#eb9a8f' WHEN 5 THEN '#f6b896' WHEN 6 THEN '#e8a3a8' WHEN 7 THEN '#f7c3bc' END WHERE type = 'SM';
UPDATE projects SET color = CASE MOD(id, 8) WHEN 0 THEN '#1f4e8c' WHEN 1 THEN '#2a64b0' WHEN 2 THEN '#17707a' WHEN 3 THEN '#1e6b45' WHEN 4 THEN '#3a4f9a' WHEN 5 THEN '#1d6a96' WHEN 6 THEN '#3c7a2e' WHEN 7 THEN '#163a6b' END WHERE type <> 'SM';
