package vn.kma.ktx.simulator;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Nhat ky the da phat hanh (moi dong mot JSON) de may chu nho chu the va PIN sau khi khoi dong lai; du lieu khac nam
 * tren the. File chua PIN, chi dung khi thu va demo. Bo trong ktx.simulator.journal-file de tat.
 */
@Component
@ConditionalOnProperty(name = "ktx.simulator.enabled", havingValue = "true")
class SimulatorJournal {
    private static final Logger LOG = LoggerFactory.getLogger(SimulatorJournal.class);

    /** op: NEW (kem studentId), CHANGE_PIN, UNBLOCK (text la PIN moi), DESTROY. */
    record Entry(String card, String op, Long studentId, String text) {
        static Entry of(String card, String op) {
            return new Entry(card, op, null, null);
        }
    }

    private final ObjectMapper json = new ObjectMapper();
    private final Path file;

    SimulatorJournal(@Value("${ktx.simulator.journal-file:}") String path) {
        this.file = path == null || path.isBlank() ? null : Path.of(path.trim());
    }

    /** Loi ghi nhat ky khong lam hong thao tac tren the, chi mat kha nang khoi phuc. */
    synchronized void append(Entry entry) {
        if (file == null) {
            return;
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, json.writeValueAsString(entry) + System.lineSeparator(), StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            LOG.warn("Khong ghi duoc nhat ky the gia lap: {}", e.getClass().getSimpleName());
        }
    }

    synchronized List<Entry> readAll() {
        List<Entry> entries = new ArrayList<>();
        if (file == null || !Files.exists(file)) {
            return entries;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (!line.isBlank()) {
                    entries.add(json.readValue(line, Entry.class));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return entries;
    }
}
