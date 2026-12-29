package dorm.card;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import javax.smartcardio.CardException;
import javax.smartcardio.CommandAPDU;
import javax.smartcardio.ResponseAPDU;
import org.junit.jupiter.api.Test;

class P2MutexTest {
    @Test
    void twoConcurrentRequestsForOneCardUseDisjointConnections() throws Exception {
        var probe = new Probe();
        var first = new CardGateway(probe);
        var second = new CardGateway(probe);
        var workers = Executors.newFixedThreadPool(2);
        var firstInside = new CountDownLatch(1);
        var releaseFirst = new CountDownLatch(1);
        try {
            var a = workers.submit(() -> first.withSession("A", s -> {
                int state = s.status().state();
                firstInside.countDown();
                try {
                    if (!releaseFirst.await(10, SECONDS)) throw new AssertionError("Request A stalled");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new CardException("Interrupted request A", e);
                }
                return state;
            }));
            assertTrue(firstInside.await(5, SECONDS));
            var b = workers.submit(() -> second.withSession("B", s -> s.status().state()));
            // The second worker has reached the shared card, even on a slow executor.
            assertTrue(probe.secondRequested.await(5, SECONDS));
            assertThrows(TimeoutException.class, () -> b.get(150, TimeUnit.MILLISECONDS));
            assertEquals(List.of("A:open"), probe.events);
            releaseFirst.countDown();
            assertEquals(0, a.get(5, SECONDS));
            assertEquals(0, b.get(5, SECONDS));
            assertEquals(1, probe.peak.get());
            assertEquals(0, probe.active.get());
            assertEquals(List.of("A:open", "A:close", "B:open", "B:close"), probe.events);
            System.out.printf("[P2] MUTEX | requests=2 cards=1 peak=%d activeAfter=%d %s%n",
                    probe.peak.get(), probe.active.get(), probe.events);
        } finally {
            releaseFirst.countDown();
            workers.shutdownNow();
        }
    }

    /** Endpoint aliases A and B address the same card, even across gateway instances. */
    private static final class Probe implements CardTransport {
        final FakeCardTransport card = new FakeCardTransport();
        final CountDownLatch secondRequested = new CountDownLatch(1);
        final List<String> events = new CopyOnWriteArrayList<>();
        final AtomicInteger active = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();

        @Override
        public Object sessionKey(String endpoint) {
            if ("B".equals(endpoint)) secondRequested.countDown();
            return card.sessionKey(endpoint);
        }

        @Override
        public Connection open(String endpoint) throws CardException {
            var connection = card.open(endpoint);
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            events.add(endpoint + ":open");
            return new Connection() {
                @Override
                public ResponseAPDU transmit(CommandAPDU command) throws CardException {
                    return connection.transmit(command);
                }

                @Override
                public void close() throws CardException {
                    connection.close();
                    events.add(endpoint + ":close");
                    active.decrementAndGet();
                }
            };
        }
    }
}
