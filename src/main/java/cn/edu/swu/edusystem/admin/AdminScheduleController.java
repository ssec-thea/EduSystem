package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/admin/schedules")
public class AdminScheduleController {
    private final ScheduleService svc;

    public AdminScheduleController(ScheduleService svc) {
        this.svc = svc;
    }

    public record CreateBody(
            @NotNull @Positive Long teachingClassId,
            @NotNull @Positive Long classroomId,
            @NotNull @Min(1) @Max(7) Integer weekday,
            @NotNull @Min(1) @Max(255) Integer startPeriod,
            @NotNull @Min(1) @Max(255) Integer endPeriod,
            @Min(1) @Max(255) Integer startWeek,
            @Min(1) @Max(255) Integer endWeek,
            String startTime,
            String endTime) {}

    public record UpdateBody(
            @Positive Long teachingClassId,
            @Positive Long classroomId,
            @Min(1) @Max(7) Integer weekday,
            @Min(1) @Max(255) Integer startPeriod,
            @Min(1) @Max(255) Integer endPeriod,
            @Min(1) @Max(255) Integer startWeek,
            @Min(1) @Max(255) Integer endWeek,
            String startTime,
            String endTime) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                               @RequestParam(required = false) @Min(1) @Max(2) Integer semester,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.list(page, pageSize, academicYear, semester, keyword));
    }

    @GetMapping("/{classScheduleId}")
    public ApiResponse<?> get(@PathVariable @Positive Long classScheduleId) {
        return ApiResponse.ok(svc.get(classScheduleId));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.teachingClassId(), body.classroomId(), body.weekday(),
                body.startPeriod(), body.endPeriod(), body.startWeek(), body.endWeek(),
                body.startTime(), body.endTime()));
    }

    @PutMapping("/{classScheduleId}")
    public ApiResponse<?> update(@PathVariable @Positive Long classScheduleId,
                                 @Valid @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(classScheduleId, body.teachingClassId(), body.classroomId(),
                body.weekday(), body.startPeriod(), body.endPeriod(), body.startWeek(), body.endWeek(),
                body.startTime(), body.endTime()));
    }

    @DeleteMapping("/{classScheduleId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long classScheduleId) {
        return ApiResponse.ok(svc.delete(classScheduleId));
    }
}
