package vn.kma.ktx.billing;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;
import java.util.Map;

/** Khoan thu kem cach tinh (detail null voi khoan khong co du lieu tinh). */
public record InvoiceView(@JsonUnwrapped BillingRepository.Invoice invoice, InvoiceDetail detail) {

    public static List<InvoiceView> of(List<BillingRepository.Invoice> invoices, Map<Long, InvoiceDetail> details) {
        return invoices.stream().map(invoice -> new InvoiceView(invoice, details.get(invoice.id()))).toList();
    }
}
