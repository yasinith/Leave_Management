CREATE TABLE employee (
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    name                 VARCHAR(100) NOT NULL,
    email                VARCHAR(150) NOT NULL,
    password_hash        VARCHAR(100) NOT NULL,
    role                 VARCHAR(20)  NOT NULL,
    reporting_manager_id BIGINT       NULL,
    join_date            DATE         NOT NULL,
    active               BOOLEAN      NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_employee_email UNIQUE (email),
    CONSTRAINT fk_employee_manager FOREIGN KEY (reporting_manager_id) REFERENCES employee (id)
);

CREATE INDEX idx_employee_role ON employee (role);

CREATE TABLE leave_request (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    employee_id      BIGINT       NOT NULL,
    leave_type       VARCHAR(20)  NOT NULL,
    start_date       DATE         NOT NULL,
    end_date         DATE         NOT NULL,
    half_day         BOOLEAN      NOT NULL DEFAULT FALSE,
    days             DECIMAL(5,1) NOT NULL,
    reason           VARCHAR(500) NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    approver_role    VARCHAR(20)  NULL,
    approver_id      BIGINT       NULL,
    decided_by_id    BIGINT       NULL,
    decided_at       DATETIME     NULL,
    rejection_reason VARCHAR(500) NULL,
    created_at       DATETIME     NOT NULL,
    version          BIGINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_leave_employee FOREIGN KEY (employee_id) REFERENCES employee (id),
    CONSTRAINT fk_leave_approver FOREIGN KEY (approver_id) REFERENCES employee (id),
    CONSTRAINT fk_leave_decided_by FOREIGN KEY (decided_by_id) REFERENCES employee (id)
);

CREATE INDEX idx_leave_employee_status ON leave_request (employee_id, status);
CREATE INDEX idx_leave_approver_status ON leave_request (approver_id, status);
CREATE INDEX idx_leave_role_status ON leave_request (approver_role, status);
CREATE INDEX idx_leave_dates ON leave_request (start_date, end_date);
