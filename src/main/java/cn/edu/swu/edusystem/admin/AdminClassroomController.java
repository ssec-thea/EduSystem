package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/admin/classrooms")
public class AdminClassroomController {
    private final ClassroomService svc;
    public AdminClassroomController(ClassroomService svc) { this.svc = svc; }

    public record CreateBody(@NotBlank @Size(max = 10) String classroomNo,
                             @NotBlank @Size(max = 50) String building,
                             @NotNull @Min(1) @Max(65535) Integer capacity) {}

    public record UpdateBody(String classroomNo, String building, Integer capacity, String classroomStatus) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) String building,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.list(page, pageSize, building, keyword));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.create(body.classroomNo(), body.building(), body.capacity()));
    }

    @PutMapping("/{classroomId}")
    public ApiResponse<?> update(@PathVariable @Positive Long classroomId, @RequestBody UpdateBody body) {
        return ApiResponse.ok(svc.update(classroomId, body.classroomNo(), body.building(), body.capacity(), body.classroomStatus()));
    }

    @DeleteMapping("/{classroomId}")
    public ApiResponse<?> delete(@PathVariable @Positive Long classroomId) {
        return ApiResponse.ok(svc.delete(classroomId));
    }
}
