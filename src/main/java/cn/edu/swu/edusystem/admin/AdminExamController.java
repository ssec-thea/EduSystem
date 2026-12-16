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

@RestController
@Validated
@RequestMapping("/admin/exams")
public class AdminExamController {
    private final ExamService svc;

    public AdminExamController(ExamService svc) {
        this.svc = svc;
    }

    public record CreateBody(
            @NotNull @Positive Long courseId,
            @NotBlank @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
            @NotNull @Min(1) @Max(3) Integer semester,
            @NotBlank @Size(max = 30) String examType,
            @NotBlank String examDate,
            @NotBlank String startTime,
            @NotBlank String endTime) {}

    public record UpdateBody(
            @Size(max = 100) String name,
            String examDate,
            String startTime,
            String endTime) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                               @RequestParam(required = false) @Min(1) @Max(3) Integer semester,
                               @RequestParam(required = false) @Positive Long courseId,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.list(page, pageSize, academicYear, semester, courseId, keyword));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.createSession(body.courseId(), body.academicYear(), body.semester(),
                body.examType(), body.examDate(), body.startTime(), body.endTime()));
    }

    @PutMapping("/{examId}")
    public ApiResponse<?> update(@PathVariable @Positive Long examId, @Valid @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(examId, body.name(), body.examDate(), body.startTime(), body.endTime()));
    }

    @DeleteMapping("/{examId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long examId) {
        return ApiResponse.ok(svc.delete(examId));
    }

    @GetMapping("/{examId}/candidates")
    public ApiResponse<?> candidates(@PathVariable @Positive Long examId,
                                     @RequestParam(defaultValue = "1") @Min(1) int page,
                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                                     @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                                     @RequestParam(required = false) @Min(1) @Max(3) Integer semester) {
        return ApiResponse.ok(svc.candidates(examId, page, pageSize, academicYear, semester));
    }

    @GetMapping("/{examId}/enrollments")
    public ApiResponse<?> enrollments(@PathVariable @Positive Long examId) {
        return ApiResponse.ok(svc.enrollments(examId));
    }

    /** 一键分配全部未分配考生，座位号由服务端随机生成。 */
    @PostMapping("/{examId}/candidates")
    public ApiResponse<?> assignCandidates(@PathVariable @Positive Long examId) {
        return ApiResponse.ok(svc.assignAllCandidates(examId));
    }

    @DeleteMapping("/{examId}/candidates/{enrollmentId}")
    public ApiResponse<?> removeCandidate(@PathVariable @Positive Long examId,
                                          @PathVariable @Positive Long enrollmentId) {
        return ApiResponse.ok(svc.removeCandidate(examId, enrollmentId));
    }
}
