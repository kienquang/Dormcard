-- Cach tinh cua tung khoan thu, chot tai thoi diem tao (don gia, so nguoi o doi sau khong lam doi phieu cu).
CREATE TABLE invoice_detail (
    invoice_id       BIGINT     NOT NULL CONSTRAINT pk_invoice_detail PRIMARY KEY
                     CONSTRAINT fk_detail_invoice REFERENCES invoice (id),
    room_code        VARCHAR(20) NULL,
    previous_reading BIGINT     NULL,
    current_reading  BIGINT     NULL,
    quantity         BIGINT     NOT NULL,
    unit_price       BIGINT     NOT NULL,
    occupants        INT        NOT NULL
);

-- Bo sung cho khoan dien nuoc da tao truoc do, CHI khi tinh lai tu chi so, don gia va so nguoi dang o ra dung so tien.
INSERT INTO invoice_detail (invoice_id, room_code, previous_reading, current_reading, quantity, unit_price, occupants)
SELECT i.id, b.code + '-' + r.code, p.reading, c.reading, c.reading - p.reading, t.unit_price, n.occupants
FROM invoice i
JOIN student s ON s.id = i.student_id
JOIN room r ON r.id = s.room_id
JOIN building b ON b.id = r.building_id
JOIN meter_reading c ON c.room_id = r.id AND c.kind = i.kind AND c.period = i.period
JOIN meter_reading p ON p.room_id = r.id AND p.kind = i.kind
     AND p.period = CONVERT(CHAR(7), DATEADD(MONTH, -1, CONVERT(DATE, i.period + '-01')), 126)
CROSS APPLY (SELECT TOP 1 unit_price FROM tariff WHERE kind = i.kind AND valid_from <= i.period
             ORDER BY valid_from DESC) t
CROSS APPLY (SELECT COUNT(*) AS occupants FROM student o WHERE o.room_id = r.id) n
WHERE i.kind IN ('ELECTRIC', 'WATER')
  AND ABS(i.amount * n.occupants - (c.reading - p.reading) * t.unit_price) < n.occupants;
