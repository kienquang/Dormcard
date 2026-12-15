import { METER_KIND_LABELS, SERVICE_LABELS } from '../../core/labels';
import { formatMoney } from '../../core/money.pipe';
import { viPeriod } from '../../shared/format';
import { DocLine } from '../../shared/print/print-doc';
import { InvoiceDetail, invoiceFormula, meterText } from './invoice-formula';

const TOPUP = 1;
const DATE_TIME = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'short', timeStyle: 'medium' });

export interface Receipt {
  title: string;
  number: string;
  lines: DocLine[];
}

export interface PaidTransaction {
  id: number;
  cardId: string;
  type: number;
  serviceCode: number;
  amount: number;
  balanceAfter: number;
  timestamp: number;
  terminalId: number;
}

export interface PrintableInvoice {
  id: number;
  studentCode: string;
  fullName: string;
  kind: string;
  period: string;
  amount: number;
  paid: boolean;
  paidTransactionId: number | null;
  detail: InvoiceDetail | null;
}

/** Biên lai cho một giao dịch trên thẻ; chủ thẻ có thể chưa tra được. */
export function transactionReceipt(txn: PaidTransaction, holder: string): Receipt {
  const topup = txn.type === TOPUP;
  return {
    title: topup ? 'BIÊN LAI NẠP TIỀN VÀO THẺ' : 'BIÊN LAI THANH TOÁN BẰNG THẺ',
    number: `GD-${txn.id}`,
    lines: [
      { label: 'Chủ thẻ', value: holder },
      { label: 'Mã thẻ', value: txn.cardId },
      { label: 'Nội dung', value: topup ? 'Nạp tiền vào ví' : SERVICE_LABELS[txn.serviceCode] },
      { label: 'Số tiền', value: formatMoney(txn.amount) },
      { label: 'Số dư sau giao dịch', value: formatMoney(txn.balanceAfter) },
      { label: 'Thời gian', value: DATE_TIME.format(txn.timestamp * 1000) },
      { label: 'Thiết bị', value: String(txn.terminalId) },
    ],
  };
}

/** Khoản chưa thu in thành phiếu báo thu, đã thu thành phiếu thu. */
export function invoiceReceipt(invoice: PrintableInvoice): Receipt {
  // Chỉ số và cách tính chỉ in khi khoản thu có lưu dữ liệu tính.
  const calculation = [
    { label: 'Chỉ số công tơ', value: meterText(invoice.detail) },
    { label: 'Cách tính', value: invoiceFormula(invoice) },
  ].filter((line) => line.value);
  return {
    title: invoice.paid ? 'PHIẾU THU' : 'PHIẾU BÁO THU',
    number: `KT-${invoice.id}`,
    lines: [
      { label: 'Sinh viên', value: `${invoice.studentCode} - ${invoice.fullName}` },
      { label: 'Khoản', value: `${METER_KIND_LABELS[invoice.kind]} kỳ ${viPeriod(invoice.period)}` },
      ...calculation,
      { label: 'Số tiền', value: formatMoney(invoice.amount) },
      {
        label: 'Tình trạng',
        value: invoice.paid ? `Đã thu (giao dịch GD-${invoice.paidTransactionId})` : 'Chưa thu',
      },
    ],
  };
}
