package vn.kma.ktx.student;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

/** Du lieu them hoac sua ho so. Do dai theo byte UTF-8 duoc kiem tra o StudentService. */
public record StudentInput(
        @NotBlank @Pattern(regexp = "\\s*[A-Za-z0-9]{1,12}\\s*") String studentCode,
        @NotBlank String fullName,
        @NotNull LocalDate dateOfBirth,
        String className,
        Long roomId,
        @NotNull LocalDate contractEnd) {
}
