-- Schema backend the ky tuc xa (SQL Server). Chu so huu: P3.
-- Gia tri tren the: card_id 8 byte; terminal_id, counter, timestamp la so 4 byte khong dau (luu BIGINT).

CREATE TABLE building (
    id   BIGINT IDENTITY(1,1) CONSTRAINT pk_building PRIMARY KEY,
    code VARCHAR(8)    NOT NULL CONSTRAINT uq_building_code UNIQUE,
    name NVARCHAR(100) NOT NULL
);

CREATE TABLE room (
    id          BIGINT IDENTITY(1,1) CONSTRAINT pk_room PRIMARY KEY,
    building_id BIGINT     NOT NULL CONSTRAINT fk_room_building REFERENCES building (id),
    code        VARCHAR(8) NOT NULL,
    capacity    TINYINT    NOT NULL CONSTRAINT ck_room_capacity CHECK (capacity BETWEEN 1 AND 20),
    CONSTRAINT uq_room_code UNIQUE (building_id, code)
);

-- Do dai full_name (48) va class_name (32) tinh theo byte UTF-8: backend kiem tra, cot chi gioi han so ky tu.
CREATE TABLE student (
    id            BIGINT IDENTITY(1,1) CONSTRAINT pk_student PRIMARY KEY,
    student_code  VARCHAR(12)  NOT NULL CONSTRAINT uq_student_code UNIQUE,
    full_name     NVARCHAR(48) NOT NULL,
    date_of_birth DATE         NOT NULL,
    class_name    NVARCHAR(32) NULL,
    room_id       BIGINT       NULL CONSTRAINT fk_student_room REFERENCES room (id),
    contract_end  DATE         NOT NULL
);

CREATE TABLE app_user (
    id                   BIGINT IDENTITY(1,1) CONSTRAINT pk_app_user PRIMARY KEY,
    username             VARCHAR(64)  NOT NULL CONSTRAINT uq_app_user_username UNIQUE,
    password_hash        VARCHAR(100) NOT NULL,
    role                 VARCHAR(8)   NOT NULL CONSTRAINT ck_app_user_role CHECK (role IN ('ADMIN', 'STUDENT', 'GUARD', 'CASHIER')),
    student_id           BIGINT       NULL CONSTRAINT fk_app_user_student REFERENCES student (id),
    must_change_password BIT          NOT NULL CONSTRAINT df_app_user_must_change DEFAULT 1,
    disabled             BIT          NOT NULL CONSTRAINT df_app_user_disabled DEFAULT 0,
    created_at           DATETIME2(3) NOT NULL CONSTRAINT df_app_user_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT ck_app_user_student CHECK ((role = 'STUDENT' AND student_id IS NOT NULL) OR (role <> 'STUDENT' AND student_id IS NULL))
);
CREATE UNIQUE INDEX ux_app_user_student ON app_user (student_id) WHERE student_id IS NOT NULL;

-- Chi luu bam SHA-256 cua token lam moi.
CREATE TABLE refresh_token (
    id         BIGINT IDENTITY(1,1) CONSTRAINT pk_refresh_token PRIMARY KEY,
    user_id    BIGINT       NOT NULL CONSTRAINT fk_refresh_token_user REFERENCES app_user (id),
    token_hash BINARY(32)   NOT NULL CONSTRAINT uq_refresh_token_hash UNIQUE,
    expires_at DATETIME2(3) NOT NULL,
    revoked_at DATETIME2(3) NULL
);

-- state: 0 chua phat hanh, 1 ACTIVE, 2 admin khoa, 3 huy.
CREATE TABLE card (
    card_id              BINARY(8)      NOT NULL CONSTRAINT pk_card PRIMARY KEY,
    student_id           BIGINT         NOT NULL CONSTRAINT fk_card_student REFERENCES student (id),
    state                TINYINT        NOT NULL CONSTRAINT ck_card_state CHECK (state BETWEEN 0 AND 3),
    modulus              VARBINARY(128) NULL,
    exponent             VARBINARY(3)   NULL,
    certificate          VARBINARY(128) NULL,
    balance              BIGINT         NOT NULL CONSTRAINT df_card_balance DEFAULT 0
                                        CONSTRAINT ck_card_balance CHECK (balance BETWEEN 0 AND 50000000),
    last_counter         BIGINT         NOT NULL CONSTRAINT df_card_counter DEFAULT 0,
    last_txn_timestamp   BIGINT         NOT NULL CONSTRAINT df_card_txn_ts DEFAULT 0,
    access_expires_at    BIGINT         NULL,
    curfew_start         SMALLINT       NULL CONSTRAINT ck_card_curfew_start CHECK (curfew_start BETWEEN 0 AND 1439),
    curfew_end           SMALLINT       NULL CONSTRAINT ck_card_curfew_end CHECK (curfew_end BETWEEN 0 AND 1439),
    needs_reconciliation BIT            NOT NULL CONSTRAINT df_card_reconcile DEFAULT 0,
    issued_at            DATETIME2(3)   NOT NULL CONSTRAINT df_card_issued DEFAULT SYSUTCDATETIME()
);
-- Moi sinh vien chi co mot the chua bi huy.
CREATE UNIQUE INDEX ux_card_student_live ON card (student_id) WHERE state <> 3;

CREATE TABLE terminal (
    terminal_id BIGINT        NOT NULL CONSTRAINT pk_terminal PRIMARY KEY,
    type        TINYINT       NOT NULL CONSTRAINT ck_terminal_type CHECK (type IN (1, 2)),
    name        NVARCHAR(100) NOT NULL,
    active      BIT           NOT NULL CONSTRAINT df_terminal_active DEFAULT 1
);

CREATE TABLE wallet_transaction (
    id            BIGINT IDENTITY(1,1) CONSTRAINT pk_wallet_transaction PRIMARY KEY,
    card_id       BINARY(8)      NOT NULL CONSTRAINT fk_txn_card REFERENCES card (card_id),
    counter       BIGINT         NOT NULL,
    type          TINYINT        NOT NULL CONSTRAINT ck_txn_type CHECK (type IN (1, 2)),
    amount        BIGINT         NOT NULL CONSTRAINT ck_txn_amount CHECK (amount > 0),
    service_code  TINYINT        NOT NULL CONSTRAINT ck_txn_service CHECK (service_code BETWEEN 0 AND 5),
    card_timestamp BIGINT        NOT NULL,
    terminal_id   BIGINT         NOT NULL CONSTRAINT fk_txn_terminal REFERENCES terminal (terminal_id),
    balance_after BIGINT         NOT NULL,
    signature     VARBINARY(128) NOT NULL,
    created_by    BIGINT         NOT NULL CONSTRAINT fk_txn_user REFERENCES app_user (id),
    created_at    DATETIME2(3)   NOT NULL CONSTRAINT df_txn_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT uq_txn_card_counter UNIQUE (card_id, counter)
);

CREATE TABLE access_log (
    id             BIGINT IDENTITY(1,1) CONSTRAINT pk_access_log PRIMARY KEY,
    card_id        BINARY(8)    NOT NULL CONSTRAINT fk_access_card REFERENCES card (card_id),
    sequence_no    INT          NOT NULL,
    direction      TINYINT      NOT NULL CONSTRAINT ck_access_direction CHECK (direction IN (1, 2)),
    violation      BIT          NOT NULL,
    card_timestamp BIGINT       NOT NULL,
    gate_id        BIGINT       NOT NULL CONSTRAINT fk_access_gate REFERENCES terminal (terminal_id),
    created_at     DATETIME2(3) NOT NULL CONSTRAINT df_access_created DEFAULT SYSUTCDATETIME(),
    CONSTRAINT uq_access_event UNIQUE (card_id, sequence_no, card_timestamp)
);

CREATE TABLE meter_reading (
    id          BIGINT IDENTITY(1,1) CONSTRAINT pk_meter_reading PRIMARY KEY,
    room_id     BIGINT      NOT NULL CONSTRAINT fk_meter_room REFERENCES room (id),
    kind        VARCHAR(8)  NOT NULL CONSTRAINT ck_meter_kind CHECK (kind IN ('ELECTRIC', 'WATER')),
    period      CHAR(7)     NOT NULL,
    reading     BIGINT      NOT NULL CONSTRAINT ck_meter_value CHECK (reading >= 0),
    recorded_by BIGINT      NOT NULL CONSTRAINT fk_meter_user REFERENCES app_user (id),
    CONSTRAINT uq_meter_period UNIQUE (room_id, kind, period)
);

CREATE TABLE tariff (
    kind       VARCHAR(8) NOT NULL CONSTRAINT ck_tariff_kind CHECK (kind IN ('ELECTRIC', 'WATER')),
    unit_price BIGINT     NOT NULL CONSTRAINT ck_tariff_price CHECK (unit_price > 0),
    valid_from CHAR(7)    NOT NULL,
    CONSTRAINT pk_tariff PRIMARY KEY (kind, valid_from)
);

CREATE TABLE invoice (
    id                  BIGINT IDENTITY(1,1) CONSTRAINT pk_invoice PRIMARY KEY,
    student_id          BIGINT     NOT NULL CONSTRAINT fk_invoice_student REFERENCES student (id),
    kind                VARCHAR(8) NOT NULL CONSTRAINT ck_invoice_kind CHECK (kind IN ('ELECTRIC', 'WATER', 'OTHER')),
    period              CHAR(7)    NOT NULL,
    amount              BIGINT     NOT NULL CONSTRAINT ck_invoice_amount CHECK (amount > 0),
    paid_transaction_id BIGINT     NULL CONSTRAINT fk_invoice_txn REFERENCES wallet_transaction (id),
    CONSTRAINT uq_invoice_period UNIQUE (student_id, kind, period)
);

CREATE TABLE blacklist (
    id         BIGINT IDENTITY(1,1) CONSTRAINT pk_blacklist PRIMARY KEY,
    card_id    BINARY(8)     NOT NULL CONSTRAINT fk_blacklist_card REFERENCES card (card_id),
    reason     NVARCHAR(200) NOT NULL,
    added_by   BIGINT        NOT NULL CONSTRAINT fk_blacklist_user REFERENCES app_user (id),
    added_at   DATETIME2(3)  NOT NULL CONSTRAINT df_blacklist_added DEFAULT SYSUTCDATETIME(),
    removed_at DATETIME2(3)  NULL
);
CREATE UNIQUE INDEX ux_blacklist_active ON blacklist (card_id) WHERE removed_at IS NULL;

CREATE TABLE security_alert (
    id          BIGINT IDENTITY(1,1) CONSTRAINT pk_security_alert PRIMARY KEY,
    card_id     BINARY(8)     NULL,
    kind        VARCHAR(16)   NOT NULL CONSTRAINT ck_alert_kind CHECK (kind IN ('REPLAY', 'MISSING', 'LEDGER_MISMATCH', 'BAD_SIGNATURE')),
    detail      NVARCHAR(200) NOT NULL,
    created_at  DATETIME2(3)  NOT NULL CONSTRAINT df_alert_created DEFAULT SYSUTCDATETIME(),
    resolved_at DATETIME2(3)  NULL
);

-- Nhat ky chi them: moi dong chua bam cua dong truoc (backend tinh), sua mot dong thi chuoi dut.
CREATE TABLE audit_log (
    id          BIGINT IDENTITY(1,1) CONSTRAINT pk_audit_log PRIMARY KEY,
    occurred_at DATETIME2(3)  NOT NULL,
    actor       VARCHAR(64)   NOT NULL,
    action      VARCHAR(40)   NOT NULL,
    object_type VARCHAR(40)   NOT NULL,
    object_id   VARCHAR(64)   NOT NULL,
    description NVARCHAR(200) NOT NULL,
    prev_hash   BINARY(32)    NOT NULL,
    hash        BINARY(32)    NOT NULL CONSTRAINT uq_audit_hash UNIQUE
);
