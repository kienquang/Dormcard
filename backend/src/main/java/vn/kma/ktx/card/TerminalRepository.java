package vn.kma.ktx.card;

import java.util.List;
import java.util.Optional;

public interface TerminalRepository {
    int GATE = 1;
    int CASHIER = 2;

    record Terminal(long terminalId, int type, String name, boolean active) {
        /** true neu thiet bi dang hoat dong va dung loai. */
        public boolean is(int expectedType) {
            return active && type == expectedType;
        }
    }

    List<Terminal> list();

    Optional<Terminal> find(long terminalId);

    void insert(Terminal terminal);
}
