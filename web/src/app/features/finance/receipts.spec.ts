import { invoiceReceipt, transactionReceipt } from './receipts';

describe('printable receipts', () => {
  const txn = { id: 9, cardId: 'AA', type: 1, serviceCode: 0, amount: 100000, balanceAfter: 100000, timestamp: 0, terminalId: 7 };
  const invoice = { id: 3, studentCode: 'SV1', fullName: 'A', kind: 'ROOM', period: '2026-12', amount: 300000, paid: false, paidTransactionId: null, detail: null };

  it('should_title_a_topup_receipt_and_number_it_by_transaction', () => {
    const receipt = transactionReceipt(txn, 'SV1 - A');

    expect(receipt.title).toBe('BIÊN LAI NẠP TIỀN VÀO THẺ');
    expect(receipt.number).toBe('GD-9');
  });

  it('should_print_an_unpaid_invoice_as_a_payment_notice', () => {
    const receipt = invoiceReceipt(invoice);

    expect(receipt.title).toBe('PHIẾU BÁO THU');
    expect(receipt.lines[1].value).toBe('Tiền phòng kỳ 12/2026');
  });

  it('should_print_how_the_amount_was_calculated', () => {
    const detail = { roomCode: null, previousReading: null, currentReading: null, quantity: 1, unitPrice: 300000, occupants: 1 };

    const receipt = invoiceReceipt({ ...invoice, detail });

    expect(receipt.lines[2]).toEqual({ label: 'Cách tính', value: '1 tháng × 300.000 đ = 300.000 đ' });
  });

  it('should_refer_to_the_transaction_of_a_paid_invoice', () => {
    const receipt = invoiceReceipt({ ...invoice, paid: true, paidTransactionId: 9 });

    expect(receipt.title).toBe('PHIẾU THU');
    expect(receipt.lines[3].value).toContain('GD-9');
  });
});
