package vn.kma.ktx.card;

import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcCardStockRepository implements CardStockRepository {
    private final JdbcClient jdbc;

    JdbcCardStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean exists(byte[] cardId) {
        return jdbc.sql("SELECT COUNT(*) FROM card_stock WHERE card_id = ?").param(cardId).query(Integer.class)
                .single() > 0;
    }

    @Override
    public void insert(Stock stock) {
        jdbc.sql("INSERT INTO card_stock (card_id, modulus, exponent, certificate) VALUES (?, ?, ?, ?)")
                .params(stock.cardId(), stock.modulus(), stock.exponent(), stock.certificate()).update();
    }

    @Override
    public Optional<Stock> takeOldest() {
        // UPDLOCK + READPAST: hai yeu cau gan dong thoi khong lay trung mot the.
        Optional<Stock> next = jdbc.sql("""
                SELECT TOP 1 card_id, modulus, exponent, certificate
                  FROM card_stock WITH (UPDLOCK, READPAST, ROWLOCK)
                 ORDER BY created_at, card_id
                """)
                .query((rows, rowNumber) -> new Stock(rows.getBytes("card_id"), rows.getBytes("modulus"),
                        rows.getBytes("exponent"), rows.getBytes("certificate")))
                .optional();
        next.ifPresent(stock -> jdbc.sql("DELETE FROM card_stock WHERE card_id = ?").param(stock.cardId()).update());
        return next;
    }

    @Override
    public int count() {
        return jdbc.sql("SELECT COUNT(*) FROM card_stock").query(Integer.class).single();
    }
}
