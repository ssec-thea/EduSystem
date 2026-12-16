package cn.edu.swu.edusystem.student;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/student")
public class StudentEnrollmentController {
 private final StudentEnrollmentService service;
 private final StudentReadService reads;
 public StudentEnrollmentController(StudentEnrollmentService service,StudentReadService reads){this.service=service;this.reads=reads;}
 private Long userId(org.springframework.security.core.Authentication a){return Long.valueOf(a.getName());}
 public record EnrollBody(@NotNull @Positive Long teachingClassId){}
 @GetMapping("/teaching-classes")
 public ApiResponse<?> available(org.springframework.security.core.Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) @Positive Long courseId,@RequestParam(required=false) String keyword)
 {return ApiResponse.ok(service.available(userId(a),page,pageSize,academicYear,semester,courseId,keyword));}
 @PostMapping("/enrollments") public ApiResponse<?> enroll(org.springframework.security.core.Authentication a,@Valid @RequestBody EnrollBody body){return ApiResponse.ok(service.enroll(userId(a),body.teachingClassId()));}
 @DeleteMapping("/enrollments/{enrollmentId}") public ApiResponse<?> drop(org.springframework.security.core.Authentication a,@PathVariable @Positive Long enrollmentId){return ApiResponse.ok(service.drop(userId(a),enrollmentId));}
 @GetMapping("/enrollments") public ApiResponse<?> enrollments(org.springframework.security.core.Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) String keyword){return ApiResponse.ok(service.enrollments(userId(a),page,pageSize,academicYear,semester,keyword));}
 @GetMapping("/schedule") public ApiResponse<?> schedule(org.springframework.security.core.Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="100") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) @Min(1) @Max(30) Integer week,@RequestParam(required=false) String keyword){return ApiResponse.ok(reads.schedule(userId(a),page,pageSize,academicYear,semester,week,keyword));}
 @GetMapping("/exams") public ApiResponse<?> exams(org.springframework.security.core.Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) String examName,@RequestParam(required=false) String location,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{2}-\\d{2}") String examDate){return ApiResponse.ok(reads.exams(userId(a),page,pageSize,academicYear,semester,examName,location,examDate));}
 @GetMapping("/grades") public ApiResponse<?> grades(org.springframework.security.core.Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) String keyword){return ApiResponse.ok(reads.grades(userId(a),page,pageSize,academicYear,semester,keyword));}
 @GetMapping("/profile") public ApiResponse<?> profile(org.springframework.security.core.Authentication a){return ApiResponse.ok(reads.profile(userId(a)));}
}
