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

@RestController @Validated @RequestMapping("/admin/students")
public class AdminStudentController {
    private final PersonService svc;
    public AdminStudentController(PersonService svc) { this.svc = svc; }

    public record CreateBody(
            @NotBlank @Size(max = 12) String studentNo,
            @NotBlank @Size(max = 30) String name,
            @NotBlank @Pattern(regexp = "male|female") String gender,
            @NotNull @Min(1) Long majorId,
            @NotNull @Min(2000) @Max(2100) Integer enrollmentYear,
            @NotBlank @Size(max = 30) String className,
            String phone,
            String nationalId) {}

    public record UpdateBody(String name, String gender, Long majorId, String phone, String nationalId,
                             String className, Integer enrollmentYear, String studentStatus) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) String keyword,
                               @RequestParam(defaultValue = "false") boolean unlinked) {
        return ApiResponse.ok(svc.students(page, pageSize, keyword, unlinked));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.createStudent(body.studentNo(), body.name(), body.gender(), body.majorId(),
                body.enrollmentYear(), body.className(), body.phone(), body.nationalId()));
    }

    @PutMapping("/{studentId}")
    public ApiResponse<?> update(@PathVariable @Positive Long studentId, @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.updateStudent(studentId, body.name(), body.gender(), body.majorId(), body.phone(),
                body.nationalId(), body.className(), body.enrollmentYear(), body.studentStatus()));
    }

    @DeleteMapping("/{studentId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long studentId) {
        return ApiResponse.ok(svc.deleteStudent(studentId));
    }
}
