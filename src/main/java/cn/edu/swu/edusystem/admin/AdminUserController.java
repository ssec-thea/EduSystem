package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/admin/users")
public class AdminUserController {
    private final PersonService svc;
    public AdminUserController(PersonService svc) { this.svc = svc; }
    private long currentUserId(Authentication a) { return Long.parseLong(a.getName()); }

    public record StatusBody(@NotBlank @Pattern(regexp = "active|disabled") String status) {}
    public record PasswordBody(@NotBlank @Size(min = 6, max = 100) String newPassword) {}
    public record CreateBody(
            @NotBlank @Size(max = 30) String username,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotBlank @Pattern(regexp = "admin|student|teacher") String role,
            Long studentId,
            Long employeeId) {}

    @GetMapping
    public ApiResponse<?> list(@RequestParam(defaultValue = "1") @Min(1) int page,
                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int pageSize,
                               @RequestParam(required = false) String role,
                               @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(svc.users(page, pageSize, role, keyword));
    }

    @PostMapping
    public ApiResponse<?> create(@Valid @RequestBody CreateBody body) {
        return ApiResponse.ok(svc.createUser(body.username(), body.password(), body.role(), body.studentId(), body.employeeId()));
    }

    @PutMapping("/{userId}/status")
    public ApiResponse<?> setStatus(Authentication a, @PathVariable @Positive Long userId,
                                    @Valid @RequestBody StatusBody body) {
        return ApiResponse.ok(svc.setStatus(currentUserId(a), userId, body.status()));
    }

    @PutMapping("/{userId}/password")
    public ApiResponse<?> resetPassword(@PathVariable @Positive Long userId, @Valid @RequestBody PasswordBody body) {
        return ApiResponse.ok(svc.resetPassword(userId, body.newPassword()));
    }
}
