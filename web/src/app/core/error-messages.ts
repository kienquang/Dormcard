import { HttpErrorResponse } from '@angular/common/http';

/** Dịch theo mã lỗi ổn định của API (không dựa vào trường message). */
const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'Sai tên đăng nhập hoặc mật khẩu',
  TOO_MANY_ATTEMPTS: 'Bạn đã nhập sai quá nhiều lần, hãy thử lại sau 15 phút',
  WRONG_OLD_PASSWORD: 'Mật khẩu hiện tại không đúng',
  WEAK_PASSWORD: 'Mật khẩu mới phải từ 10 ký tự, tối đa 72 byte và khác mật khẩu cũ',
  VALIDATION: 'Dữ liệu nhập chưa hợp lệ',
  UNAUTHENTICATED: 'Phiên đăng nhập đã hết hạn',
  INVALID_REFRESH_TOKEN: 'Phiên đăng nhập đã hết hạn',
  FORBIDDEN: 'Bạn không có quyền thực hiện thao tác này',
  DUPLICATE: 'Dữ liệu đã tồn tại',
  REQUEST_PENDING: 'Bạn đã có một yêu cầu cùng loại đang chờ duyệt',
  TOO_MANY_ORDERS: 'Bạn đang có 3 lệnh nạp chưa hoàn tất',
  STATUS_CHANGED: 'Trạng thái đã thay đổi, hãy tải lại',
  REASON_REQUIRED: 'Từ chối phải ghi lý do',
  REQUEST_NOT_FOUND: 'Không tìm thấy yêu cầu',
  ORDER_NOT_FOUND: 'Không tìm thấy lệnh nạp',
  CARD_NOT_TERMINATED: 'Phải hủy hẳn thẻ cũ trước khi chuyển số dư',
  NEEDS_RECONCILIATION: 'Thẻ cũ đang cần đối soát nên chưa chuyển được',
  NO_BALANCE: 'Thẻ cũ không còn số dư',
  NOTHING_TO_NOTIFY: 'Không có sinh viên nào còn nợ kỳ này',
  ALREADY_TRANSFERRED: 'Số dư của thẻ này đã được chuyển',
  ALREADY_IN_ROOM: 'Sinh viên đang ở một phòng, hãy dùng chuyển phòng',
  NOT_IN_ROOM: 'Sinh viên chưa được xếp phòng',
  SAME_ROOM: 'Sinh viên đang ở chính phòng này',
  ROOM_REQUIRED: 'Phải chọn phòng',
  CONTRACT_END_PAST: 'Hạn hợp đồng phải từ hôm nay trở đi',
  INVALID_RENEWAL: 'Hạn mới phải muộn hơn hạn hiện tại và chưa qua',
  ALERT_NOT_FOUND: 'Cảnh báo này đã được xử lý hoặc không tồn tại',
  INVALID_PHOTO: 'Ảnh không hợp lệ (cần JPEG dưới 200 KB)',
  KEYS_NOT_CONFIGURED: 'Máy chủ chưa cấu hình khóa phát hành thẻ (ktx.keys)',
  CARD_NOT_FOUND: 'Không tìm thấy thẻ',
  INVALID_STATE_CHANGE: 'Không đổi được trạng thái thẻ như vậy',
  CARD_NOT_PERSONALIZED: 'Thẻ chưa phát hành xong (chưa có chứng thư)',
  ALREADY_BLACKLISTED: 'Thẻ đã nằm trong blacklist',
  NOT_BLACKLISTED: 'Thẻ không nằm trong blacklist',
  TERMINAL_EXISTS: 'Mã thiết bị đã tồn tại',
  READING_EXISTS: 'Phòng đã có chỉ số của kỳ này',
  READING_OUT_OF_ORDER: 'Chỉ số phải không nhỏ hơn kỳ trước và không lớn hơn kỳ sau',
  TARIFF_EXISTS: 'Đã có đơn giá bắt đầu từ kỳ này',
  TARIFF_MISSING: 'Chưa có đơn giá cho kỳ này, hãy thêm ở màn Đơn giá',
  AMOUNT_TOO_LARGE: 'Khoản thu quá lớn, kiểm tra lại chỉ số công tơ',
  STUDENT_CODE_TAKEN: 'Mã sinh viên đã tồn tại',
  STUDENT_NOT_FOUND: 'Không tìm thấy hồ sơ sinh viên',
  NAME_TOO_LONG: 'Họ tên quá dài (tối đa 48 byte, chữ có dấu tính 2 đến 3 byte)',
  CLASS_TOO_LONG: 'Tên lớp quá dài (tối đa 32 byte)',
  INVALID_DATES: 'Ngày sinh phải trước hôm nay và hạn hợp đồng phải sau ngày sinh',
  ROOM_NOT_FOUND: 'Không có phòng này',
  ROOM_FULL: 'Phòng đã đủ người',
  ROOM_OCCUPIED: 'Phòng đang có người ở nên không đổi được tòa hoặc mã phòng',
  ROOM_CODE_TAKEN: 'Tòa này đã có phòng cùng mã',
  CAPACITY_BELOW_OCCUPIED: 'Sức chứa không được nhỏ hơn số người đang ở',
  BUILDING_NOT_FOUND: 'Không tìm thấy tòa nhà',
  BUILDING_OCCUPIED: 'Tòa đang có người ở nên không đổi được mã tòa',
  BUILDING_CODE_TAKEN: 'Mã tòa đã tồn tại',
  INVALID_USERNAME: 'Tên đăng nhập gồm 3 đến 64 ký tự: a-z, 0-9, dấu chấm, gạch',
  USERNAME_TAKEN: 'Tên đăng nhập đã tồn tại',
  STUDENT_REQUIRED: 'Phải chọn sinh viên cho tài khoản này',
  STUDENT_NOT_ALLOWED: 'Vai trò này không gắn với sinh viên',
  STUDENT_HAS_ACCOUNT: 'Sinh viên này đã có tài khoản',
  CANNOT_MODIFY_SELF: 'Không thể tự sửa tài khoản của chính mình',
  ROLE_NOT_CHANGEABLE: 'Tài khoản sinh viên không đổi vai trò, hãy tạo tài khoản riêng',
  USER_NOT_FOUND: 'Không tìm thấy tài khoản',
};

export function errorCode(error: unknown): string | null {
  if (error instanceof HttpErrorResponse && typeof error.error?.code === 'string') {
    return error.error.code;
  }
  return null;
}

export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse && (error.status === 0 || error.status === 504)) {
    return 'Không kết nối được máy chủ';
  }
  const code = errorCode(error);
  return (code && MESSAGES[code]) || 'Đã xảy ra lỗi, vui lòng thử lại';
}
