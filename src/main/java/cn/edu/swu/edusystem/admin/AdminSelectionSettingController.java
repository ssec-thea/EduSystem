package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/admin/selection-settings")
public class AdminSelectionSettingController {
    private final SelectionSettingService svc;
    public AdminSelectionSettingController(SelectionSettingService svc) { this.svc = svc; }

    public record CreateBody(
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
            @NotNull @Min(1) @Max(2) Integer semester,
            @NotBlank String startAt,
            @NotBlank String endAt,
            @NotBlank @Pattern(regexp = "enabled|disabled") String status) {}

    public record UpdateBody(String academicYear, Integer semester, String startAt, String endAt, String status) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize) {
        return ApiResponse.ok(svc.list(page, pageSize));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.academicYear(), body.semester(), body.startAt(), body.endAt(), body.status()));
    }

    @PutMapping("/{selectionSettingId}")
    public ApiResponse<?> update(@PathVariable @Positive Long selectionSettingId, @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(selectionSettingId, body.academicYear(), body.semester(),
                body.startAt(), body.endAt(), body.status()));
    }
}
