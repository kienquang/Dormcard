-- Chuyen so du tu the da huy sang the moi: moi the nguon chi chuyen duoc mot lan.
ALTER TABLE topup_order ADD source_card CHAR(16) NULL, applied_counter BIGINT NULL;
GO
CREATE UNIQUE INDEX ux_topup_source_card ON topup_order (source_card) WHERE source_card IS NOT NULL;
