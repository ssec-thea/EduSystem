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

@RestController
@Validated
@RequestMapping("/admin/exam-schedules")
public class AdminExamScheduleController {
    private final ExamScheduleService svc;

    public AdminExamScheduleController(ExamScheduleService svc) {
        this.svc = svc;
    }

    public record CreateBody(
            @NotNull @Positive Long examId,
            @NotNull @Positive Long classroomId,
            @NotBlank String examDate,
            @NotBlank String startTime,
            @NotBlank String endTime) {}

    public record UpdateBody(
            @Positive Long examId,
            @Positive Long classroomId,
            String examDate,
            String startTime,
            String endTime) {}

    public record InvigilatorBody(@NotNull @Positive Long employeeId) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                               @RequestParam(required = false) @Min(1) @Max(2) Integer semester) {
        return ApiResponse.ok(svc.list(page, pageSize, academicYear, semester));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.examId(), body.classroomId(), body.examDate(),
                body.startTime(), body.endTime()));
    }

    @PutMapping("/{examScheduleId}")
    public ApiResponse<?> update(@PathVariable @Positive Long examScheduleId,
                                 @Valid @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(examScheduleId, body.examId(), body.classroomId(),
                body.examDate(), body.startTime(), body.endTime()));
    }

    @DeleteMapping("/{examScheduleId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long examScheduleId) {
        return ApiResponse.ok(svc.delete(examScheduleId));
    }

    @GetMapping("/{examScheduleId}/invigilators")
    public ApiResponse<?> invigilators(@PathVariable @Positive Long examScheduleId,
                                       @RequestParam(defaultValue = "1") @Min(1) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize) {
        return ApiResponse.ok(svc.invigilators(examScheduleId, page, pageSize));
    }

    @PostMapping("/{examScheduleId}/invigilators")
    public ApiResponse<?> addInvigilator(@PathVariable @Positive Long examScheduleId,
                                         @Valid @RequestBody InvigilatorBody body) {
        return ApiResponse.ok(svc.addInvigilator(examScheduleId, body.employeeId()));
    }

    @DeleteMapping("/{examScheduleId}/invigilators/{employeeId}")
    public ApiResponse<?> removeInvigilator(@PathVariable @Positive Long examScheduleId,
                                            @PathVariable @Positive Long employeeId) {
        return ApiResponse.ok(svc.removeInvigilator(examScheduleId, employeeId));
    }
}
