-- Kho the: chip da ghi xong (co khoa va chung thu) nhung chua gan cho sinh vien nao.
-- Gan the = chuyen mot dong tu kho sang bang card, khong can cham vao chip.
CREATE TABLE card_stock (
    card_id     BINARY(8)      NOT NULL CONSTRAINT pk_card_stock PRIMARY KEY,
    modulus     VARBINARY(256) NOT NULL,
    exponent    VARBINARY(3)   NOT NULL,
    certificate VARBINARY(256) NOT NULL,
    created_at  DATETIME2(3)   NOT NULL CONSTRAINT df_card_stock_created DEFAULT SYSUTCDATETIME()
);
