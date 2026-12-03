package vn.kma.ktx.student;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

class PhotoServiceTest {
    private final PhotoRepository photos = mock(PhotoRepository.class);
    private final StudentRepository students = mock(StudentRepository.class);
    private final PhotoService service = new PhotoService(photos, students, mock(AuditTrail.class));

    @BeforeEach
    void setUp() {
        when(students.existsById(1)).thenReturn(true);
    }

    private static byte[] image(String format, int width, int height) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private String codeOf(byte[] data) {
        String code = assertThrows(ApiException.class, () -> service.save("admin", 1, data)).code();
        verify(photos, never()).save(anyLong(), any());
        return code;
    }

    @Test
    void should_save_a_small_jpeg() throws IOException {
        byte[] jpeg = image("jpg", 300, 400);

        service.save("admin", 1, jpeg);

        verify(photos).save(1, jpeg);
    }

    @Test
    void should_reject_a_png() throws IOException {
        assertEquals("INVALID_PHOTO", codeOf(image("png", 30, 40)));
    }

    @Test
    void should_reject_oversized_dimensions() throws IOException {
        assertEquals("INVALID_PHOTO", codeOf(image("jpg", 1201, 10)));
    }

    @Test
    void should_reject_bytes_that_are_not_an_image() {
        assertEquals("INVALID_PHOTO", codeOf(new byte[] {1, 2, 3}));
    }
}
