# Web quản trị ký túc xá (Angular 20, AG Grid, AG Charts)

## Chạy khi phát triển
1. Chạy backend (`../backend`, cổng 8080).
2. `npm install` (lần đầu), rồi `npm start`, mở `http://localhost:4200/`. Proxy chuyển `/api` sang backend; đổi cổng bằng `KTX_API_PORT`.
3. Đăng nhập bằng quản trị viên đã cấu hình ở backend; lần đầu phải đổi mật khẩu tạm.

## Cổng sinh viên
Tài khoản `STUDENT` vào `#/student`: xem hồ sơ, thẻ và số dư, giao dịch, khoản thu, lịch sử ra vào của chính mình
(API `/api/me/*`). Chỉ xem; báo mất thẻ làm trên ứng dụng Android.

## Dữ liệu
Mọi màn đều gọi backend thật; không còn dữ liệu mẫu.

## Cho P4 (màn thiết bị đầu cuối)
Vai trò `MANAGER` (quản lý KTX) và `CASHIER` (thu phí) dùng chung cây route `#/admin` với quản trị; menu và quyền vào từng màn đổi theo vai trò (`STAFF_AREA` trong `layout/nav.ts`, nhóm route theo `roleGuard` trong `app.routes.ts`). Máy chủ vẫn là nơi kiểm tra quyền thật ở từng API.

## Phiên đăng nhập
Access token chỉ nằm trong bộ nhớ; token làm mới ở `sessionStorage`, dùng một lần. Nhân đôi thẻ trình duyệt sẽ chép token này, và dùng ở cả hai thẻ khiến backend coi là lộ token rồi đăng xuất mọi phiên.

## Kiểm thử và build
`npm test` (Karma, đặt `CHROME_BIN` nếu cần), `npm run build`.
