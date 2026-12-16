package cn.edu.swu.edusystem.teacher;

import cn.edu.swu.edusystem.common.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController @Validated @RequestMapping("/teacher")
public class TeacherController {
 private final TeacherReadService reads;
 private final TeacherGradeService grades;
 public TeacherController(TeacherReadService reads,TeacherGradeService grades){this.reads=reads;this.grades=grades;}
 private Long userId(Authentication a){return Long.valueOf(a.getName());}

 public record GradeWeightsBody(@NotNull Double usualWeight,@NotNull Double midtermWeight,@NotNull Double finalWeight){}
 public record GradeBody(Double usualScore,Double midtermScore,Double finalScore){}

 @GetMapping("/teaching-classes")
 public ApiResponse<?> teachingClasses(Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) @Positive Long courseId,@RequestParam(required=false) String keyword)
 {return ApiResponse.ok(reads.teachingClasses(userId(a),page,pageSize,academicYear,semester,courseId,keyword));}

 @GetMapping("/schedule")
 public ApiResponse<?> schedule(Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="100") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) @Min(1) @Max(30) Integer week,@RequestParam(required=false) String keyword)
 {return ApiResponse.ok(reads.schedule(userId(a),page,pageSize,academicYear,semester,week,keyword));}

 @GetMapping("/exams")
 public ApiResponse<?> exams(Authentication a,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) String keyword)
 {return ApiResponse.ok(reads.exams(userId(a),page,pageSize,academicYear,semester,keyword));}

 @GetMapping("/teaching-classes/{teachingClassId}/students")
 public ApiResponse<?> students(Authentication a,@PathVariable @Positive Long teachingClassId,@RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int pageSize,@RequestParam(required=false) @Pattern(regexp="\\d{4}-\\d{4}") String academicYear,@RequestParam(required=false) @Min(1) @Max(2) Integer semester,@RequestParam(required=false) @Positive Long courseId)
 {return ApiResponse.ok(reads.students(userId(a),teachingClassId,page,pageSize,academicYear,semester,courseId));}

 @PutMapping("/teaching-classes/{teachingClassId}/grade-weights")
 public ApiResponse<?> setWeights(Authentication a,@PathVariable @Positive Long teachingClassId,@Valid @RequestBody GradeWeightsBody body)
 {return ApiResponse.ok(grades.setWeights(userId(a),teachingClassId,body.usualWeight(),body.midtermWeight(),body.finalWeight()));}

 @PutMapping("/grades/{enrollmentId}")
 public ApiResponse<?> saveGrade(Authentication a,@PathVariable @Positive Long enrollmentId,@RequestBody GradeBody body)
 {return ApiResponse.ok(grades.saveGrade(userId(a),enrollmentId,body.usualScore(),body.midtermScore(),body.finalScore()));}

 @GetMapping("/profile")
 public ApiResponse<?> profile(Authentication a){return ApiResponse.ok(reads.profile(userId(a)));}
}
