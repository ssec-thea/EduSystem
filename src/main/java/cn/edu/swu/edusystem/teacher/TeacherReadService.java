package cn.edu.swu.edusystem.teacher;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeacherReadService {
 @PersistenceContext private EntityManager em;
 @Value("${app.academic-term-start:2026-09-07}") private String academicTermStart;
 private static final List<String> PERIOD_TIMES=List.of("08:00-08:45","08:55-09:40","10:00-10:45","10:55-11:40","12:10-12:55","13:05-13:50","14:00-14:45","14:55-15:40","15:50-16:35","16:55-17:40","17:50-18:35","19:20-20:05","20:15-21:00","21:10-21:55");

 private long employeeId(Long userId){
  List<?> r=em.createNativeQuery("SELECT employee_id FROM users WHERE user_id=:u AND role='teacher' AND account_status='active'").setParameter("u",userId).getResultList();
  if(r.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"当前账号未关联有效教师档案");
  return ((Number)r.get(0)).longValue();
 }
 private void validatePage(int page,int size){if(page<1||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"分页参数无效");}
 private Map<String,Object> paged(List<?> rows,int page,int size,long total){return Map.of("items",rows,"page",page,"pageSize",size,"total",total);}
 private String currentAcademicYear(){LocalDate s=LocalDate.parse(academicTermStart);int y=s.getYear();int start=s.getMonthValue()>=8?y:y-1;return start+"-"+(start+1);}
 private int currentTermValue(){return LocalDate.parse(academicTermStart).getMonthValue()>=8?1:2;}

 public Map<String,Object> teachingClasses(Long userId,int page,int size,String year,Integer term,Long courseId,String keyword){
  validatePage(page,size);
  long eid=employeeId(userId);
  String joins=" FROM teaching_classes tc JOIN courses c ON c.course_id=tc.course_id JOIN teaching_assignments ta ON ta.teaching_class_id=tc.teaching_class_id AND ta.employee_id=:eid";
  String where=" WHERE 1=1"+(year==null?"":" AND tc.academic_year=:year")+(term==null?"":" AND tc.term=:term")+(courseId==null?"":" AND tc.course_id=:courseId")+(keyword==null||keyword.isBlank()?"":" AND (c.course_name LIKE :kw OR tc.teaching_class_no LIKE :kw)");
  String select="SELECT tc.teaching_class_id,tc.teaching_class_no,c.course_no,c.course_name,c.credits,c.total_hours,tc.academic_year,tc.term,tc.max_students,tc.class_status,tc.usual_weight,tc.midterm_weight,tc.final_weight,"
   +"(SELECT COUNT(*) FROM enrollments e WHERE e.teaching_class_id=tc.teaching_class_id),"
   +"(SELECT COUNT(*) FROM exams ex WHERE ex.teaching_class_id=tc.teaching_class_id),"
   +"(SELECT GROUP_CONCAT(DISTINCT CONCAT('周',cs.weekday,' 第',cs.start_period,'-',cs.end_period,'节 ',room.building,room.classroom_no) SEPARATOR '；') FROM class_schedules cs JOIN classrooms room ON room.classroom_id=cs.classroom_id WHERE cs.teaching_class_id=tc.teaching_class_id)";
  var q=em.createNativeQuery(select+joins+where+" ORDER BY tc.academic_year DESC,tc.term,tc.teaching_class_no LIMIT :lim OFFSET :off").setParameter("eid",eid).setParameter("lim",size).setParameter("off",(page-1)*size);
  var count=em.createNativeQuery("SELECT COUNT(*)"+joins+where).setParameter("eid",eid);
  if(year!=null){q.setParameter("year",year);count.setParameter("year",year);}
  if(term!=null){q.setParameter("term",term);count.setParameter("term",term);}
  if(courseId!=null){q.setParameter("courseId",courseId);count.setParameter("courseId",courseId);}
  if(keyword!=null&&!keyword.isBlank()){String kw="%"+keyword.trim()+"%";q.setParameter("kw",kw);count.setParameter("kw",kw);}
  List<Map<String,Object>> items=new ArrayList<>();
  for(Object o:q.getResultList()){
   Object[] a=(Object[])o;Map<String,Object> m=new LinkedHashMap<>();
   m.put("teachingClassId",a[0]);m.put("teachingClassNo",a[1]);m.put("courseNo",a[2]);m.put("courseName",a[3]);m.put("credits",a[4]);m.put("totalHours",a[5]);
   m.put("academicYear",a[6]);m.put("term",a[7]);m.put("maxStudents",a[8]);m.put("classStatus",a[9]);
   m.put("usualWeight",a[10]);m.put("midtermWeight",a[11]);m.put("finalWeight",a[12]);
   m.put("enrolledCount",a[13]);m.put("examCount",a[14]);m.put("scheduleText",a[15]);
   items.add(m);
  }
  return paged(items,page,size,((Number)count.getSingleResult()).longValue());
 }

 public Map<String,Object> schedule(Long userId,int page,int size,String year,Integer term,Integer week,String keyword){
  validatePage(page,size);
  long eid=employeeId(userId);
  String filter=" WHERE ta.employee_id=:eid"+(year==null?"":" AND tc.academic_year=:year")+(term==null?"":" AND tc.term=:term")+(week==null?"":" AND cs.start_week<=:week AND cs.end_week>=:week")+(keyword==null||keyword.isBlank()?"":" AND c.course_name LIKE :kw");
  String joins=" FROM teaching_assignments ta JOIN teaching_classes tc ON tc.teaching_class_id=ta.teaching_class_id JOIN courses c ON c.course_id=tc.course_id JOIN class_schedules cs ON cs.teaching_class_id=tc.teaching_class_id JOIN classrooms r ON r.classroom_id=cs.classroom_id";
  String sql="SELECT cs.class_schedule_id,c.course_name,cs.weekday,cs.start_period,cs.end_period,cs.start_week,cs.end_week,CONCAT(cs.start_week,'-',cs.end_week,'周'),CONCAT(r.building,' ',r.classroom_no),c.course_no,tc.teaching_class_no,c.credits,TIME_FORMAT(cs.start_time,'%H:%i'),TIME_FORMAT(cs.end_time,'%H:%i'),c.course_category"
   +joins+filter+" ORDER BY cs.weekday,cs.start_period,tc.teaching_class_no LIMIT :lim OFFSET :off";
  var q=em.createNativeQuery(sql).setParameter("eid",eid).setParameter("lim",size).setParameter("off",(page-1)*size);
  var count=em.createNativeQuery("SELECT COUNT(*)"+joins+filter).setParameter("eid",eid);
  if(year!=null){q.setParameter("year",year);count.setParameter("year",year);}
  if(term!=null){q.setParameter("term",term);count.setParameter("term",term);}
  if(week!=null){q.setParameter("week",week);count.setParameter("week",week);}
  if(keyword!=null&&!keyword.isBlank()){String kw="%"+keyword.trim()+"%";q.setParameter("kw",kw);count.setParameter("kw",kw);}
  List<Map<String,Object>> timetable=new ArrayList<>();
  for(Object o:q.getResultList()){
   Object[] a=(Object[])o;Map<String,Object> m=new LinkedHashMap<>();
   m.put("classScheduleId",a[0]);m.put("courseName",a[1]);m.put("weekday",a[2]);m.put("startPeriod",a[3]);m.put("endPeriod",a[4]);
   m.put("startWeek",a[5]);m.put("endWeek",a[6]);m.put("weeksText",a[7]);m.put("classroom",a[8]);
   m.put("courseNo",a[9]);m.put("teachingClassNo",a[10]);m.put("credits",a[11]);m.put("startTime",a[12]);m.put("endTime",a[13]);m.put("courseCategory",a[14]);
   timetable.add(m);
  }
  Object[] teacher=(Object[])em.createNativeQuery("SELECT e.full_name,e.employee_no FROM employees e WHERE e.employee_id=:id").setParameter("id",eid).getSingleResult();
  Map<String,Object> info=new LinkedHashMap<>();info.put("name",teacher[0]);info.put("employeeNo",teacher[1]);
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("teacherInfo",info);out.put("timetable",timetable);out.put("periodTimes",PERIOD_TIMES);
  out.put("page",page);out.put("pageSize",size);out.put("total",((Number)count.getSingleResult()).longValue());
  out.put("currentWeek",Math.max(1,Math.toIntExact(ChronoUnit.WEEKS.between(LocalDate.parse(academicTermStart),LocalDate.now())+1)));
  out.put("academicYear",currentAcademicYear());out.put("term",currentTermValue());
  return out;
 }

 public Map<String,Object> exams(Long userId,int page,int size,String year,Integer term,String keyword){
  validatePage(page,size);
  long eid=employeeId(userId);
  String joins=" FROM invigilators inv JOIN exam_schedules es ON es.exam_schedule_id=inv.exam_schedule_id JOIN exams ex ON ex.exam_id=es.exam_id JOIN teaching_classes tc ON tc.teaching_class_id=ex.teaching_class_id JOIN courses c ON c.course_id=tc.course_id JOIN classrooms r ON r.classroom_id=es.classroom_id";
  String where=" WHERE inv.employee_id=:eid"+(year==null?"":" AND tc.academic_year=:year")+(term==null?"":" AND tc.term=:term")+(keyword==null||keyword.isBlank()?"":" AND (ex.exam_name LIKE :kw OR c.course_name LIKE :kw)");
  String select="SELECT ex.exam_id,ex.exam_no,ex.exam_name,ex.exam_type,tc.teaching_class_no,c.course_name,tc.academic_year,tc.term,es.exam_schedule_id,es.exam_date,TIME_FORMAT(es.start_time,'%H:%i'),TIME_FORMAT(es.end_time,'%H:%i'),CONCAT(r.building,' ',r.classroom_no),r.capacity,"
   +"(SELECT COUNT(*) FROM exam_candidates ec WHERE ec.exam_schedule_id=es.exam_schedule_id)";
  var q=em.createNativeQuery(select+joins+where+" ORDER BY es.exam_date,es.start_time LIMIT :lim OFFSET :off").setParameter("eid",eid).setParameter("lim",size).setParameter("off",(page-1)*size);
  var count=em.createNativeQuery("SELECT COUNT(*)"+joins+where).setParameter("eid",eid);
  if(year!=null){q.setParameter("year",year);count.setParameter("year",year);}
  if(term!=null){q.setParameter("term",term);count.setParameter("term",term);}
  if(keyword!=null&&!keyword.isBlank()){String kw="%"+keyword.trim()+"%";q.setParameter("kw",kw);count.setParameter("kw",kw);}
  List<Map<String,Object>> items=new ArrayList<>();
  for(Object o:q.getResultList()){
   Object[] a=(Object[])o;Map<String,Object> m=new LinkedHashMap<>();
   m.put("examId",a[0]);m.put("examNo",a[1]);m.put("examName",a[2]);m.put("examType",a[3]);
   m.put("teachingClassNo",a[4]);m.put("courseName",a[5]);m.put("academicYear",a[6]);m.put("term",a[7]);
   m.put("examScheduleId",a[8]);m.put("examDate",a[9]);m.put("startTime",a[10]);m.put("endTime",a[11]);
   m.put("classroom",a[12]);m.put("capacity",a[13]);m.put("candidateCount",a[14]);
   items.add(m);
  }
  return paged(items,page,size,((Number)count.getSingleResult()).longValue());
 }

 public Map<String,Object> students(Long userId,long classId,int page,int size,String year,Integer term,Long courseId){
  validatePage(page,size);
  long eid=employeeId(userId);
  List<?> tcRows=em.createNativeQuery("SELECT tc.teaching_class_id,tc.teaching_class_no,c.course_no,c.course_name,tc.academic_year,tc.term,tc.class_status,tc.max_students,tc.usual_weight,tc.midterm_weight,tc.final_weight FROM teaching_classes tc JOIN courses c ON c.course_id=tc.course_id WHERE tc.teaching_class_id=:id").setParameter("id",classId).getResultList();
  if(tcRows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"教学班不存在");
  long own=((Number)em.createNativeQuery("SELECT COUNT(*) FROM teaching_assignments WHERE teaching_class_id=:c AND employee_id=:e").setParameter("c",classId).setParameter("e",eid).getSingleResult()).longValue();
  if(own==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"无权查看该教学班学生名单");
  Object[] tc=(Object[])tcRows.get(0);
  Map<String,Object> cls=new LinkedHashMap<>();
  cls.put("teachingClassId",tc[0]);cls.put("teachingClassNo",tc[1]);cls.put("courseNo",tc[2]);cls.put("courseName",tc[3]);
  cls.put("academicYear",tc[4]);cls.put("term",tc[5]);cls.put("classStatus",tc[6]);cls.put("maxStudents",tc[7]);
  cls.put("usualWeight",tc[8]);cls.put("midtermWeight",tc[9]);cls.put("finalWeight",tc[10]);
  String where=" WHERE e.teaching_class_id=:cid"+(year==null?"":" AND tc.academic_year=:year")+(term==null?"":" AND tc.term=:term")+(courseId==null?"":" AND tc.course_id=:courseId");
  String joins=" FROM enrollments e JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id JOIN students s ON s.student_id=e.student_id JOIN majors m ON m.major_id=s.major_id LEFT JOIN grades g ON g.enrollment_id=e.enrollment_id";
  String select="SELECT e.enrollment_id,s.student_no,s.full_name,s.gender,s.class_name,m.major_name,g.usual_score,g.midterm_score,g.final_score,g.total_score,g.grade_point,DATE_FORMAT(g.updated_at,'%Y-%m-%d %H:%i:%s')";
  var q=em.createNativeQuery(select+joins+where+" ORDER BY s.student_no LIMIT :lim OFFSET :off").setParameter("cid",classId).setParameter("lim",size).setParameter("off",(page-1)*size);
  var count=em.createNativeQuery("SELECT COUNT(*)"+joins+where).setParameter("cid",classId);
  if(year!=null){q.setParameter("year",year);count.setParameter("year",year);}
  if(term!=null){q.setParameter("term",term);count.setParameter("term",term);}
  if(courseId!=null){q.setParameter("courseId",courseId);count.setParameter("courseId",courseId);}
  List<Map<String,Object>> items=new ArrayList<>();
  for(Object o:q.getResultList()){
   Object[] a=(Object[])o;Map<String,Object> m=new LinkedHashMap<>();
   m.put("enrollmentId",a[0]);m.put("studentNo",a[1]);m.put("fullName",a[2]);m.put("gender",a[3]);m.put("className",a[4]);m.put("majorName",a[5]);
   m.put("usualScore",a[6]);m.put("midtermScore",a[7]);m.put("finalScore",a[8]);m.put("totalScore",a[9]);m.put("gradePoint",a[10]);m.put("updatedAt",a[11]);
   items.add(m);
  }
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("teachingClass",cls);out.put("items",items);out.put("page",page);out.put("pageSize",size);
  out.put("total",((Number)count.getSingleResult()).longValue());
  out.put("weightsConfigured",tc[8]!=null&&tc[9]!=null&&tc[10]!=null);
  return out;
 }

 public Map<String,Object> profile(Long userId){
  long eid=employeeId(userId);
  List<?> rows=em.createNativeQuery("SELECT e.employee_id,e.employee_no,e.full_name,e.gender,e.job_title,e.phone,e.professional_title,e.employment_status,d.department_no,d.department_name FROM employees e JOIN departments d ON d.department_id=e.department_id WHERE e.employee_id=:id").setParameter("id",eid).getResultList();
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"教师档案不存在");
  Object[] a=(Object[])rows.get(0);
  Map<String,Object> profile=new LinkedHashMap<>();
  profile.put("employeeId",a[0]);profile.put("employeeNo",a[1]);profile.put("fullName",a[2]);profile.put("gender",a[3]);
  profile.put("jobTitle",a[4]);profile.put("phone",a[5]);profile.put("professionalTitle",a[6]);profile.put("employmentStatus",a[7]);
  profile.put("departmentNo",a[8]);profile.put("departmentName",a[9]);
  List<?> classRows=em.createNativeQuery("SELECT tc.teaching_class_id,tc.teaching_class_no,c.course_name,tc.academic_year,tc.term,tc.class_status FROM teaching_classes tc JOIN courses c ON c.course_id=tc.course_id JOIN teaching_assignments ta ON ta.teaching_class_id=tc.teaching_class_id AND ta.employee_id=:eid ORDER BY tc.academic_year DESC,tc.term DESC,tc.teaching_class_no").setParameter("eid",eid).getResultList();
  List<Map<String,Object>> classes=new ArrayList<>();
  for(Object o:classRows){
   Object[] b=(Object[])o;Map<String,Object> m=new LinkedHashMap<>();
   m.put("teachingClassId",b[0]);m.put("teachingClassNo",b[1]);m.put("courseName",b[2]);m.put("academicYear",b[3]);m.put("term",b[4]);m.put("classStatus",b[5]);
   classes.add(m);
  }
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("profile",profile);out.put("teachingClasses",classes);
  return out;
 }
}
