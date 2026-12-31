// Kiểu dữ liệu theo docs/contracts/openapi.yaml.

export type Role = 'ADMIN' | 'STUDENT' | 'MANAGER' | 'CASHIER';

export interface User {
  id: number;
  username: string;
  role: Role;
  studentId: number | null;
  mustChangePassword: boolean;
  disabled: boolean;
}

/** Dòng trong danh sách tài khoản, kèm sinh viên được gắn. */
export interface UserSummary extends User {
  studentCode: string | null;
  fullName: string | null;
}

export interface CreatedUser {
  user: User;
  temporaryPassword: string | null;
}

export interface Building {
  id: number;
  code: string;
  name: string;
}

export interface Room {
  id: number;
  buildingId: number;
  buildingCode: string;
  code: string;
  capacity: number;
  occupied: number;
}

export interface StudentInput {
  studentCode: string;
  fullName: string;
  dateOfBirth: string;
  className: string | null;
  roomId: number | null;
  contractEnd: string;
}

export interface Student extends StudentInput {
  id: number;
  roomCode: string | null;
  buildingCode: string | null;
}

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
  user: User;
}

export interface Card {
  cardId: string;
  studentId: number;
  studentCode: string;
  fullName: string;
  state: number;
  balance: number;
  lastCounter: number;
  blacklisted: boolean;
  needsReconciliation: boolean;
}

export interface SimulatorState {
  cardId: string;
  studentCode: string;
  fullName: string;
  cardBalance: number;
  cardCounter: number;
  serverBalance: number;
  serverCounter: number;
  blacklisted: boolean;
  needsReconciliation: boolean;
  heldReceipts: number;
  pinTries: number;
  pukTries: number;
}

/** Thẻ đang có trên đầu đọc (thẻ giả lập hoặc thẻ thật) và trạng thái PIN. */
export interface ReaderPresent {
  cardIds: string[];
  /** Tên đầu đọc đang dùng. */
  reader: string;
}

/** Kết quả quẹt thẻ: chip là dữ liệu đọc từ thẻ, denials và warnings là mã lý do. */
export interface CardScan {
  cardId: string;
  studentId: number;
  allowed: boolean;
  denials: string[];
  warnings: string[];
  chip: CardProfile;
  chipBalance: number;
  serverBalance: number;
  unpaidCount: number;
  unpaidTotal: number;
  appliedTopup: number;
}

export interface CardProfile {
  studentCode: string;
  fullName: string;
  dateOfBirth: string;
  className: string;
  room: string;
  contractEnd: string;
}

export interface SimulatorOutcome {
  ok: boolean;
  code: string | null;
  message: string;
  state: SimulatorState | null;
  profile: CardProfile | null;
}

export interface AuditVerification {
  intact: boolean;
  firstBrokenId: number | null;
}

export interface Page<T> {
  items: T[];
  total: number;
}

export interface Summary {
  students: number;
  activeCards: number;
  totalBalance: number;
  unpaidInvoices: number;
  curfewViolationsThisMonth: number;
  openAlerts: number;
}

export interface Transaction {
  id: number;
  cardId: string;
  counter: number;
  type: 1 | 2;
  amount: number;
  serviceCode: number;
  balanceAfter: number;
  timestamp: number;
  terminalId: number;
}
