package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/admin/courses")
public class AdminCourseController {
    private final CourseService svc;
    public AdminCourseController(CourseService svc) { this.svc = svc; }

    public record CreateBody(
            @NotBlank @Size(max = 10) String courseNo,
            @NotBlank @Size(max = 100) String name,
            @NotNull @DecimalMin("0.0") @DecimalMax("99.9") BigDecimal credits,
            @NotNull @Min(1) @Max(65535) Integer hours,
            @NotBlank @Size(max = 30) String courseCategory,
            @Pattern(regexp = "theory|lab|pe|politics|elective") String courseType,
            @Min(1) Long majorId) {}

    public record UpdateBody(String name, BigDecimal credits, Integer hours, String courseCategory,
                             String courseType, Long majorId, String courseStatus) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.list(page, pageSize, keyword));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.courseNo(), body.name(), body.credits(), body.hours(),
                body.courseCategory(), body.courseType(), body.majorId()));
    }

    @PutMapping("/{courseId}")
    public ApiResponse<?> update(@PathVariable @Positive Long courseId, @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(courseId, body.name(), body.credits(), body.hours(),
                body.courseCategory(), body.courseType(), body.majorId(), body.courseStatus()));
    }

    @DeleteMapping("/{courseId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long courseId) {
        return ApiResponse.ok(svc.delete(courseId));
    }
}
