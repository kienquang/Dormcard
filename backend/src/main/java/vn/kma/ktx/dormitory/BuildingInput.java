package vn.kma.ktx.dormitory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Ma toa ghi vao truong toaNha cua the nen chi nhan chu, so ASCII, toi da 8. */
public record BuildingInput(
        @NotBlank @Pattern(regexp = "\\s*[A-Za-z0-9._-]{1,8}\\s*") String code,
        @NotBlank @Size(max = 100) String name) {
}
