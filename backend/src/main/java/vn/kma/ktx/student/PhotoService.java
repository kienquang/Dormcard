package vn.kma.ktx.student;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.kma.ktx.audit.AuditTrail;
import vn.kma.ktx.web.ApiException;

/** Anh the: chi nhan JPEG nho. Khong ghi noi dung anh vao log hay nhat ky. */
@Service
public class PhotoService {
    private static final Logger LOG = LoggerFactory.getLogger(PhotoService.class);
    private static final int MAX_BYTES = 200 * 1024;
    private static final int MAX_SIDE = 1200;

    private final PhotoRepository photos;
    private final StudentRepository students;
    private final AuditTrail audit;

    public PhotoService(PhotoRepository photos, StudentRepository students, AuditTrail audit) {
        this.photos = photos;
        this.students = students;
        this.audit = audit;
    }

    public byte[] get(long studentId) {
        return photos.find(studentId).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Chưa có ảnh"));
    }

    @Transactional
    public void save(String actor, long studentId, byte[] jpeg) {
        if (!students.existsById(studentId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "STUDENT_NOT_FOUND", "Không tìm thấy sinh viên");
        }
        if (jpeg.length > MAX_BYTES || !isSmallJpeg(jpeg)) {
            LOG.warn("Anh khong hop le, studentId={}, bytes={}", studentId, jpeg.length);
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", "Ảnh phải là JPEG nhỏ hơn 200 KB");
        }
        photos.save(studentId, jpeg);
        audit.record(actor, "UPDATE_PHOTO", "STUDENT", String.valueOf(studentId), "Cập nhật ảnh thẻ");
        LOG.info("Da luu anh the, studentId={}, actor={}", studentId, actor);
    }

    /** Doc dinh dang va kich thuoc tu phan dau, khong giai nen ca anh. */
    private static boolean isSmallJpeg(byte[] data) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                return false;
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                return "JPEG".equalsIgnoreCase(reader.getFormatName())
                        && reader.getWidth(0) <= MAX_SIDE && reader.getHeight(0) <= MAX_SIDE;
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            return false;
        }
    }
}
