package vn.kma.ktx.audit;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;

/** Bam cua mot dong nhat ky = SHA-256(bam dong truoc, cac truong co kem do dai de khong ghep nham ranh gioi). */
public final class AuditHash {
    public static final int LENGTH = 32;

    public record Entry(Instant occurredAt, String actor, String action, String objectType, String objectId,
            String description) {
    }

    private AuditHash() {
    }

    public static byte[] of(byte[] previousHash, Entry entry) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.write(previousHash);
            out.writeLong(entry.occurredAt().toEpochMilli());
            for (String field : new String[] {entry.actor(), entry.action(), entry.objectType(), entry.objectId(),
                    entry.description()}) {
                byte[] value = field.getBytes(StandardCharsets.UTF_8);
                out.writeInt(value.length);
                out.write(value);
            }
            return MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM khong co SHA-256", e);
        }
    }
}
