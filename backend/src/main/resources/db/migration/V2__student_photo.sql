-- Anh the cua sinh vien (JPEG da thu nho o trinh duyet), dung de in the va hien ho so.
-- Anh ghi vao chip la ban rieng, toi da 4096 byte (muc 5.3 hop dong APDU).
CREATE TABLE student_photo (
    student_id BIGINT         NOT NULL CONSTRAINT pk_student_photo PRIMARY KEY
                              CONSTRAINT fk_photo_student REFERENCES student (id),
    content    VARBINARY(MAX) NOT NULL,
    updated_at DATETIME2(3)   NOT NULL CONSTRAINT df_photo_updated DEFAULT SYSUTCDATETIME()
);
