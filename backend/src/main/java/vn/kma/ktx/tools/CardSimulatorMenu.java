package vn.kma.ktx.tools;

import java.io.Console;
import java.util.function.Supplier;

/** Menu dong lenh cho CardSimulator. Mat khau go truc tiep vao cua so, khong luu va khong in ra. */
public final class CardSimulatorMenu {
    private static final String MENU = """

            ---- GIẢ LẬP THẺ ----
             1  Nạp tiền                    6  Thanh toán nhưng GIỮ LẠI biên nhận
             2  Thanh toán dịch vụ          7  Gửi biên nhận nhảy cóc (phải bị từ chối)
             3  Trả khoản thu điện nước     8  Gửi các biên nhận đang giữ
             4  Qua cổng: VÀO               9  Gửi lại biên nhận cũ (phải bị từ chối)
             5  Qua cổng: RA                10 Sửa số tiền biên nhận (phải bị từ chối)
             11 Đưa thẻ vào blacklist       12 Gỡ blacklist
             13 Xem thẻ                     0  Kết thúc""";

    private final Console console;
    private final CardSimulator simulator;

    private CardSimulatorMenu(Console console, CardSimulator simulator) {
        this.console = console;
        this.simulator = simulator;
    }

    public static void main(String[] args) {
        Console console = System.console();
        if (console == null) {
            System.err.println("Hãy chạy trong cửa sổ Command Prompt hoặc PowerShell.");
            return;
        }
        String url = args.length > 0 ? args[0] : "http://localhost:8080";
        console.printf("Công cụ giả lập sẽ GHI DỮ LIỆU THẬT vào database của backend tại %s%n", url);
        console.printf("(thẻ, giao dịch, lượt vào ra, 2 tài khoản tạm). Các bản ghi này không xóa được qua web.%n");
        if (!"y".equalsIgnoreCase(console.readLine("Tiếp tục? (y/n): ").trim())) {
            return;
        }
        String username = console.readLine("Tên đăng nhập admin: ");
        String password = new String(console.readPassword("Mật khẩu admin (không hiện khi gõ): "));
        try {
            CardSimulator simulator = new CardSimulator(url, username, password);
            new CardSimulatorMenu(console, simulator).run();
        } catch (RuntimeException e) {
            console.printf("%s%n", CardSimulator.explain(e));
        }
    }

    private void run() {
        try {
            simulator.prepare();
            console.printf("%s%n", simulator.issueCard());
            String choice;
            do {
                console.printf("%s%n", MENU);
                choice = console.readLine("Chọn: ");
                if (choice == null) {
                    break;
                }
                choice = choice.trim();
                perform(choice);
            } while (!"0".equals(choice));
        } finally {
            boolean destroy = "y".equalsIgnoreCase(String.valueOf(
                    console.readLine("Hủy thẻ giả lập để lần sau phát hành lại cho sinh viên này? (y/n): ")).trim());
            simulator.finish(destroy);
            console.printf("Đã khóa tài khoản tạm.%n");
        }
    }

    private void perform(String choice) {
        switch (choice) {
            case "1" -> show(() -> simulator.topup(amount("Số tiền nạp", 100_000)));
            case "2" -> show(() -> simulator.pay((int) amount("Dịch vụ 1 điện, 2 nước, 3 giặt, 4 căng tin, 5 khác", 3),
                    amount("Số tiền", 7_000)));
            case "3" -> show(simulator::payInvoice);
            case "4" -> show(() -> simulator.gate(1, yes("Trong giờ giới nghiêm?")));
            case "5" -> show(() -> simulator.gate(2, yes("Trong giờ giới nghiêm?")));
            case "6" -> show(() -> simulator.holdPayment(amount("Số tiền", 5_000)));
            case "7" -> show(() -> simulator.skipAheadPayment(amount("Số tiền", 5_000)));
            case "8" -> show(simulator::sendHeld);
            case "9" -> show(simulator::replayLast);
            case "10" -> show(simulator::tamperLast);
            case "11" -> show(simulator::blacklist);
            case "12" -> show(simulator::unblacklist);
            case "13" -> show(simulator::status);
            case "0" -> {
            }
            default -> console.printf("Không có chức năng này.%n");
        }
    }

    private void show(Supplier<String> action) {
        try {
            console.printf("=> %s%n", action.get());
        } catch (RuntimeException e) {
            console.printf("=> %s%n", CardSimulator.explain(e));
        }
    }

    private long amount(String label, long fallback) {
        String text = console.readLine("%s [%d]: ", label, fallback).trim();
        return text.isEmpty() ? fallback : Long.parseLong(text);
    }

    private boolean yes(String question) {
        return "y".equalsIgnoreCase(console.readLine("%s (y/n) [n]: ", question).trim());
    }
}
