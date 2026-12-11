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

@RestController @Validated @RequestMapping("/admin/teachers")
public class AdminTeacherController {
    private final PersonService svc;
    public AdminTeacherController(PersonService svc) { this.svc = svc; }

    public record CreateBody(
            @NotBlank @Size(max = 10) String employeeNo,
            @NotBlank @Size(max = 30) String name,
            @NotBlank @Pattern(regexp = "male|female") String gender,
            @NotNull @Min(1) Long departmentId,
            String jobTitle,
            String phone,
            String professionalTitle,
            String nationalId) {}

    public record UpdateBody(String name, String gender, Long departmentId, String jobTitle, String phone,
                             String professionalTitle, String nationalId, String employmentStatus) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) String keyword,
                               @RequestParam(defaultValue = "false") boolean unlinked) {
        return ApiResponse.ok(svc.teachers(page, pageSize, keyword, unlinked));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.createTeacher(body.employeeNo(), body.name(), body.gender(), body.departmentId(),
                body.jobTitle(), body.phone(), body.professionalTitle(), body.nationalId()));
    }

    @PutMapping("/{employeeId}")
    public ApiResponse<?> update(@PathVariable @Positive Long employeeId, @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.updateTeacher(employeeId, body.name(), body.gender(), body.departmentId(),
                body.jobTitle(), body.phone(), body.professionalTitle(), body.nationalId(), body.employmentStatus()));
    }

    @DeleteMapping("/{employeeId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long employeeId) {
        return ApiResponse.ok(svc.deleteTeacher(employeeId));
    }
}
