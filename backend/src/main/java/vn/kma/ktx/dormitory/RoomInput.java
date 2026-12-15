package vn.kma.ktx.dormitory;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Ma phong ghi vao truong soPhong cua the nen chi nhan chu, so ASCII, toi da 8. */
public record RoomInput(
        @NotNull Long buildingId,
        @NotBlank @Pattern(regexp = "\\s*[A-Za-z0-9._-]{1,8}\\s*") String code,
        @NotNull @Min(1) @Max(20) Integer capacity) {
}
