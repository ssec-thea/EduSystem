package cn.edu.swu.edusystem.admin;

import cn.edu.swu.edusystem.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin")
public class AdminReferenceController {
    private final ReferenceService svc;
    public AdminReferenceController(ReferenceService svc) { this.svc = svc; }

    @GetMapping("/departments")
    public ApiResponse<?> departments() {
        return ApiResponse.ok(svc.departments());
    }

    @GetMapping("/majors")
    public ApiResponse<?> majors() {
        return ApiResponse.ok(svc.majors());
    }

    @GetMapping("/administrative-classes")
    public ApiResponse<?> administrativeClasses() {
        return ApiResponse.ok(svc.administrativeClasses());
    }
}
