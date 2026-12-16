-- MySQL / TiDB copy of db/migration (used with the mysql profile, see application-mysql.properties).
-- Each db/migration/V<n> has a twin here with the same version and description, written in MySQL syntax:
-- AUTO_INCREMENT instead of IDENTITY, DATETIME(6) instead of TIMESTAMP(6) (no 2038 limit, no time zone shift).
-- /*T![auto_id_cache] AUTO_ID_CACHE=1 */ is read by TiDB only (MySQL skips it as a comment): ids count up 1, 2, 3
-- like MySQL instead of jumping by thousands between TiDB servers.
-- Never edit a migration that has run; add a new V<n>__*.sql to both folders instead.

CREATE TABLE todo (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    title      VARCHAR(255),
    done       BOOLEAN NOT NULL,
    created_at DATETIME(6)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE TABLE users (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(50)  NOT NULL,
    email      VARCHAR(100) NOT NULL,
    phone      VARCHAR(20),
    grade      VARCHAR(30),
    job_title  VARCHAR(50),
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;
