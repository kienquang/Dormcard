package vn.kma.ktx.selfservice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InMemorySelfService {
    private InMemorySelfService() {
    }

    public static final class Requests implements SupportRequestRepository {
        private final Map<Long, SupportRequest> rows = new LinkedHashMap<>();

        @Override
        public long insert(long studentId, String type, String note) {
            long id = rows.size() + 1;
            rows.put(id, new SupportRequest(id, studentId, "SV" + studentId, "A", type, note, SupportRequest.PENDING,
                    null, Instant.EPOCH));
            return id;
        }

        @Override
        public List<SupportRequest> list(Long studentId) {
            return rows.values().stream().filter(r -> studentId == null || r.studentId() == studentId).toList();
        }

        @Override
        public Optional<SupportRequest> find(long id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public boolean transition(long id, String from, String to, String response, String actor) {
            SupportRequest r = rows.get(id);
            if (r == null || !r.status().equals(from)) {
                return false;
            }
            rows.put(id, new SupportRequest(id, r.studentId(), r.studentCode(), r.fullName(), r.type(), r.note(), to,
                    response == null ? r.response() : response, r.createdAt()));
            return true;
        }
    }

    public static final class Orders implements TopupOrderRepository {
        private final Map<Long, TopupOrder> rows = new LinkedHashMap<>();

        @Override
        public long insert(long studentId, long amount) {
            long id = rows.size() + 1;
            rows.put(id, new TopupOrder(id, studentId, "SV" + studentId, "A", amount, TopupOrder.WAITING_PAYMENT,
                    null, Instant.EPOCH, null));
            return id;
        }

        @Override
        public long insertTransfer(long studentId, long amount, String sourceCard, String actor) {
            long id = rows.size() + 1;
            rows.put(id, new TopupOrder(id, studentId, "SV" + studentId, "A", amount, TopupOrder.PAID, null,
                    Instant.EPOCH, sourceCard));
            return id;
        }

        @Override
        public void recordCounter(long id, long counter) {
        }

        @Override
        public List<TopupOrder> list(Long studentId) {
            return rows.values().stream().filter(o -> studentId == null || o.studentId() == studentId).toList();
        }

        @Override
        public Optional<TopupOrder> find(long id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public boolean transition(long id, String from, String to, String actor, String appliedCard) {
            TopupOrder o = rows.get(id);
            if (o == null || !o.status().equals(from)) {
                return false;
            }
            rows.put(id, new TopupOrder(id, o.studentId(), o.studentCode(), o.fullName(), o.amount(), to,
                    appliedCard, o.createdAt(), o.sourceCard()));
            return true;
        }
    }
}
