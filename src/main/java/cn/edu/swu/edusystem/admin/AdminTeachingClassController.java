package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Validated
@RequestMapping("/admin/teaching-classes")
public class AdminTeachingClassController {
    private final TeachingClassService svc;

    public AdminTeachingClassController(TeachingClassService svc) {
        this.svc = svc;
    }

    public record CreateBody(
            @NotNull @Positive Long courseId,
            @NotBlank @Size(max = 12) String teachingClassNo,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
            @NotNull @Min(1) @Max(2) Integer semester,
            @Min(1) @Max(65535) Integer capacity,
            @Positive Long adminMajorId,
            @Min(2000) @Max(2100) Integer adminEnrollmentYear,
            @Size(max = 30) String adminClassName,
            List<@Positive Long> teacherIds) {}

    public record UpdateBody(
            @Positive Long courseId,
            @Size(max = 12) String teachingClassNo,
            @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
            @Min(1) @Max(2) Integer semester,
            @Min(1) @Max(65535) Integer capacity,
            @Pattern(regexp = "pending|registration_open|in_progress|completed|cancelled") String status) {}

    public record AssignBody(@NotNull @Positive Long employeeId) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                               @RequestParam(required = false) @Min(1) @Max(2) Integer semester,
                               @RequestParam(required = false) @Positive Long courseId,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.list(page, pageSize, academicYear, semester, courseId, keyword));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.courseId(), body.teachingClassNo(), body.academicYear(),
                body.semester(), body.capacity(), body.adminMajorId(), body.adminEnrollmentYear(),
                body.adminClassName(), body.teacherIds()));
    }

    @PutMapping("/{teachingClassId}")
    public ApiResponse<?> update(@PathVariable @Positive Long teachingClassId,
                                 @Valid @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(teachingClassId, body.courseId(), body.teachingClassNo(),
                body.academicYear(), body.semester(), body.capacity(), body.status()));
    }

    @DeleteMapping("/{teachingClassId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long teachingClassId) {
        return ApiResponse.ok(svc.delete(teachingClassId));
    }

    @GetMapping("/{teachingClassId}/teachers")
    public ApiResponse<?> teachers(@PathVariable @Positive Long teachingClassId,
                                   @RequestParam(defaultValue = "1") @Min(1) int page,
                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                                   @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                                   @RequestParam(required = false) @Min(1) @Max(2) Integer semester,
                                   @RequestParam(required = false) @Positive Long courseId) {
        return ApiResponse.ok(svc.teachers(teachingClassId, page, pageSize, academicYear, semester, courseId));
    }

    @PostMapping("/{teachingClassId}/teachers")
    public ApiResponse<?> assign(@PathVariable @Positive Long teachingClassId,
                                 @Valid @RequestBody AssignBody body) {
        return ApiResponse.ok(svc.assign(teachingClassId, body.employeeId()));
    }

    @DeleteMapping("/{teachingClassId}/teachers/{employeeId}")
    public ApiResponse<?> unassign(@PathVariable @Positive Long teachingClassId,
                                   @PathVariable @Positive Long employeeId) {
        return ApiResponse.ok(svc.unassign(teachingClassId, employeeId));
    }
}
