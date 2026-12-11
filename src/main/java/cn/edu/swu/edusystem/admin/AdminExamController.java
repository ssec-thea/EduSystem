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
import java.util.ArrayList;
import java.util.List;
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
            @NotNull @Positive Long teachingClassId,
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 30) String examType) {}

    public record UpdateBody(
            @Positive Long teachingClassId,
            @Size(max = 100) String name,
            @Size(max = 30) String examType) {}

    public record Assignment(
            @NotNull @Positive Long enrollmentId,
            @NotNull @Positive Long examScheduleId,
            @Size(max = 20) String seatNo) {}

    public record CandidateBody(@NotNull @Size(min = 1) @Valid List<Assignment> assignments) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) @Pattern(regexp = "\\d{4}-\\d{4}") String academicYear,
                               @RequestParam(required = false) @Min(1) @Max(2) Integer semester) {
        return ApiResponse.ok(svc.list(page, pageSize, academicYear, semester));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.teachingClassId(), body.name(), body.examType()));
    }

    @PutMapping("/{examId}")
    public ApiResponse<?> update(@PathVariable @Positive Long examId, @Valid @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(examId, body.teachingClassId(), body.name(), body.examType()));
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
                                     @RequestParam(required = false) @Min(1) @Max(2) Integer semester) {
        return ApiResponse.ok(svc.candidates(examId, page, pageSize, academicYear, semester));
    }

    @GetMapping("/{examId}/enrollments")
    public ApiResponse<?> enrollments(@PathVariable @Positive Long examId) {
        return ApiResponse.ok(svc.enrollments(examId));
    }

    @PostMapping("/{examId}/candidates")
    public ApiResponse<?> assignCandidates(@PathVariable @Positive Long examId,
                                           @Valid @RequestBody CandidateBody body) {
        List<ExamService.CandidateAssignment> items = new ArrayList<>();
        for (Assignment a : body.assignments()) {
            items.add(new ExamService.CandidateAssignment(a.enrollmentId(), a.examScheduleId(), a.seatNo()));
        }
        return ApiResponse.ok(svc.assignCandidates(examId, items));
    }
}
