-- Vai tro GUARD (bao ve cong) doi thanh MANAGER (quan ly ky tuc xa).
ALTER TABLE app_user DROP CONSTRAINT ck_app_user_role;
UPDATE app_user SET role = 'MANAGER' WHERE role = 'GUARD';
ALTER TABLE app_user ADD CONSTRAINT ck_app_user_role CHECK (role IN ('ADMIN', 'STUDENT', 'MANAGER', 'CASHIER'));
