-- Giao thuc P2: khoa the RSA-2048 (modulus 256 byte), chu ky SHA256withRSA (256 byte).
-- The va bien nhan ky bang khoa 1024 bit truoc day khong con xac minh duoc; chi la du lieu demo/gia lap.
ALTER TABLE card ALTER COLUMN modulus VARBINARY(256) NULL;
ALTER TABLE card ALTER COLUMN certificate VARBINARY(256) NULL;
ALTER TABLE wallet_transaction ALTER COLUMN signature VARBINARY(256) NOT NULL;
