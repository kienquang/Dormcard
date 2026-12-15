-- Yeu cau ho tro va lenh nap tien online cua sinh vien.
CREATE TABLE support_request (
    id          BIGINT IDENTITY(1,1) CONSTRAINT pk_support_request PRIMARY KEY,
    student_id  BIGINT        NOT NULL CONSTRAINT fk_support_student REFERENCES student (id),
    type        VARCHAR(20)   NOT NULL CONSTRAINT ck_support_type CHECK (type IN
                    ('REISSUE_CARD', 'UNLOCK_PIN', 'CHANGE_ROOM', 'EXTEND_CONTRACT', 'UPDATE_PROFILE', 'OTHER')),
    note        NVARCHAR(500) NOT NULL,
    status      VARCHAR(10)   NOT NULL CONSTRAINT ck_support_status CHECK (status IN
                    ('PENDING', 'APPROVED', 'REJECTED', 'DONE')),
    response    NVARCHAR(500) NULL,
    handled_by  NVARCHAR(100) NULL,
    created_at  DATETIME2(3)  NOT NULL CONSTRAINT df_support_created DEFAULT SYSUTCDATETIME(),
    updated_at  DATETIME2(3)  NOT NULL CONSTRAINT df_support_updated DEFAULT SYSUTCDATETIME()
);

-- Lenh nap: WAITING_PAYMENT -> PAID -> APPLYING -> APPLIED, hoac CANCELLED. APPLYING giu lenh khi dang ghi len chip
-- de mot lenh khong bao gio duoc cong hai lan.
CREATE TABLE topup_order (
    id           BIGINT IDENTITY(1,1) CONSTRAINT pk_topup_order PRIMARY KEY,
    student_id   BIGINT        NOT NULL CONSTRAINT fk_topup_student REFERENCES student (id),
    amount       BIGINT        NOT NULL CONSTRAINT ck_topup_amount CHECK (amount > 0),
    status       VARCHAR(16)   NOT NULL CONSTRAINT ck_topup_status CHECK (status IN
                    ('WAITING_PAYMENT', 'PAID', 'APPLYING', 'APPLIED', 'CANCELLED')),
    handled_by   NVARCHAR(100) NULL,
    applied_card CHAR(16)      NULL,
    created_at   DATETIME2(3)  NOT NULL CONSTRAINT df_topup_created DEFAULT SYSUTCDATETIME(),
    updated_at   DATETIME2(3)  NOT NULL CONSTRAINT df_topup_updated DEFAULT SYSUTCDATETIME()
);
