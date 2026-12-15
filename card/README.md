# Thư viện thẻ của P2 (card-core, card-issuer)

Chép từ gói `Dormcard-P2` (P2 là tác giả). `card-core` có `CardGateway` gửi APDU qua PC/SC, jCardSim hoặc
`FakeCardTransport`; backend dùng nó cho thẻ giả lập. Bảng APDU và định dạng dữ liệu ký: `docs/p2-apdu.md`.

Backend phụ thuộc `vn.dormcard:card-core`, nên cài vào kho Maven cục bộ trước khi dựng backend:

```
cd card
mvn install
```
