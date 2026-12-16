-- 고객사 (customers) and their contracts (계약).
-- A project may name its customer (projects.customer_id). A contract belongs to one project, and its
-- counterparty is that project's customer. One project can hold several contracts (최초, 변경, 하자보수); a new SM term is a new project.
-- amount is in won, VAT excluded; it may stay empty while the contract is still being negotiated.
-- A 변경 (CHANGE) contract points to the contract it changes (parent_contract_id) and holds the total
-- after the change, so the latest signed change replaces its parent's amount in totals.
-- A 해지 (TERMINATED) contract records the day it was terminated.

CREATE TABLE customers (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    name              VARCHAR(100) NOT NULL,
    business_number   VARCHAR(20),
    contact_name      VARCHAR(50),
    contact_phone     VARCHAR(30),
    contact_email     VARCHAR(100),
    memo              VARCHAR(500),
    created_at        DATETIME(6) NOT NULL,
    CONSTRAINT uk_customers_name UNIQUE (name)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

ALTER TABLE projects ADD COLUMN customer_id BIGINT;
ALTER TABLE projects ADD CONSTRAINT fk_projects_customer FOREIGN KEY (customer_id) REFERENCES customers (id);
CREATE INDEX ix_projects_customer ON projects (customer_id);

CREATE TABLE contracts (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    project_id  BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    kind        VARCHAR(20)  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    signed_date DATE,
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    amount      BIGINT,
    parent_contract_id BIGINT,
    terminated_date    DATE,
    memo        VARCHAR(500),
    created_at  DATETIME(6) NOT NULL,
    CONSTRAINT fk_contracts_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_contracts_parent FOREIGN KEY (parent_contract_id) REFERENCES contracts (id)
) /*T![auto_id_cache] AUTO_ID_CACHE=1 */;

CREATE INDEX ix_contracts_project ON contracts (project_id);
