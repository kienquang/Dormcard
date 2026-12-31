-- Phieu bao thu da gui cho sinh vien theo ky; so tien lay truc tiep tu khoan thu nen khong luu o day.
CREATE TABLE payment_notice (
    student_id BIGINT       NOT NULL CONSTRAINT fk_notice_student REFERENCES student (id),
    period     CHAR(7)      NOT NULL,
    sent_at    DATETIME2(0) NOT NULL,
    sent_by    BIGINT       NOT NULL CONSTRAINT fk_notice_user REFERENCES app_user (id),
    CONSTRAINT pk_payment_notice PRIMARY KEY (student_id, period)
);
