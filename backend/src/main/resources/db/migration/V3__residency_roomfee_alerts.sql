-- Gia phong theo nguoi moi thang. Phong chua co dong o day thi khong tinh tien phong.
CREATE TABLE room_fee (
    room_id     BIGINT NOT NULL CONSTRAINT pk_room_fee PRIMARY KEY CONSTRAINT fk_room_fee_room REFERENCES room (id),
    monthly_fee BIGINT NOT NULL CONSTRAINT ck_room_fee CHECK (monthly_fee BETWEEN 1 AND 50000000)
);

-- Them loai khoan thu ROOM (tien phong).
ALTER TABLE invoice DROP CONSTRAINT ck_invoice_kind;
ALTER TABLE invoice ADD CONSTRAINT ck_invoice_kind CHECK (kind IN ('ELECTRIC', 'WATER', 'OTHER', 'ROOM'));

-- Lich su noi tru: nhan phong, gia han, chuyen phong, tra phong. Chi them, khong sua.
CREATE TABLE residency_event (
    id           BIGINT IDENTITY(1,1) CONSTRAINT pk_residency_event PRIMARY KEY,
    student_id   BIGINT        NOT NULL CONSTRAINT fk_residency_student REFERENCES student (id),
    type         VARCHAR(10)   NOT NULL
                 CONSTRAINT ck_residency_type CHECK (type IN ('CHECK_IN', 'RENEW', 'TRANSFER', 'CHECK_OUT')),
    from_room_id BIGINT        NULL CONSTRAINT fk_residency_from REFERENCES room (id),
    to_room_id   BIGINT        NULL CONSTRAINT fk_residency_to REFERENCES room (id),
    old_end      DATE          NOT NULL,
    new_end      DATE          NOT NULL,
    note         NVARCHAR(200) NULL,
    created_by   VARCHAR(64)   NOT NULL,
    created_at   DATETIME2(3)  NOT NULL CONSTRAINT df_residency_created DEFAULT SYSUTCDATETIME()
);
CREATE INDEX ix_residency_student ON residency_event (student_id, id);

-- Ket qua xu ly canh bao.
ALTER TABLE security_alert ADD resolution NVARCHAR(200) NULL, resolved_by VARCHAR(64) NULL;
