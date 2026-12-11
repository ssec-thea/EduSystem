package cn.edu.swu.edusystem.teacher;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TeacherGradeService {
 @PersistenceContext private EntityManager em;

 private long employeeId(Long userId){
  List<?> r=em.createNativeQuery("SELECT employee_id FROM users WHERE user_id=:u AND role='teacher' AND account_status='active'").setParameter("u",userId).getResultList();
  if(r.isEmpty())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"当前账号未关联有效教师档案");
  return ((Number)r.get(0)).longValue();
 }
 private void requireOwner(long eid,long classId){
  long own=((Number)em.createNativeQuery("SELECT COUNT(*) FROM teaching_assignments WHERE teaching_class_id=:c AND employee_id=:e").setParameter("c",classId).setParameter("e",eid).getSingleResult()).longValue();
  if(own==0)throw new ResponseStatusException(HttpStatus.FORBIDDEN,"无权操作该教学班");
 }
 private BigDecimal weight(double value,String name){
  if(value<0||value>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,name+"必须在 0–100 之间");
  return BigDecimal.valueOf(value).setScale(2,RoundingMode.HALF_UP);
 }
 private BigDecimal score(Double value,String name){
  if(value==null)return null;
  if(value<0||value>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,name+"必须在 0–100 之间");
  return BigDecimal.valueOf(value).setScale(2,RoundingMode.HALF_UP);
 }
 private String lit(BigDecimal value){return value==null?"NULL":value.toPlainString();}

 @Transactional public Map<String,Object> setWeights(Long userId,long classId,double usual,double midterm,double fin){
  long eid=employeeId(userId);
  BigDecimal uw=weight(usual,"平时成绩权重"),mw=weight(midterm,"期中成绩权重"),fw=weight(fin,"期末成绩权重");
  if(uw.add(mw).add(fw).compareTo(BigDecimal.valueOf(100))!=0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"三项权重合计必须为 100");
  List<?> exists=em.createNativeQuery("SELECT 1 FROM teaching_classes WHERE teaching_class_id=:id").setParameter("id",classId).getResultList();
  if(exists.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"教学班不存在");
  requireOwner(eid,classId);
  em.createNativeQuery("UPDATE teaching_classes SET usual_weight=:u,midterm_weight=:m,final_weight=:f WHERE teaching_class_id=:id")
   .setParameter("u",uw).setParameter("m",mw).setParameter("f",fw).setParameter("id",classId).executeUpdate();
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("teachingClassId",classId);out.put("usualWeight",uw);out.put("midtermWeight",mw);out.put("finalWeight",fw);
  return out;
 }

 @Transactional public Map<String,Object> saveGrade(Long userId,long enrollmentId,Double usualScore,Double midtermScore,Double finalScore){
  long eid=employeeId(userId);
  List<?> rows=em.createNativeQuery("SELECT e.teaching_class_id,tc.usual_weight,tc.midterm_weight,tc.final_weight,tc.class_status FROM enrollments e JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id WHERE e.enrollment_id=:id").setParameter("id",enrollmentId).getResultList();
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"选课记录不存在");
  Object[] info=(Object[])rows.get(0);
  long classId=((Number)info[0]).longValue();
  requireOwner(eid,classId);
  if("completed".equals(info[4]))throw new ResponseStatusException(HttpStatus.CONFLICT,"教学班已结课，不能再修改学生成绩");
  if(info[1]==null||info[2]==null||info[3]==null)throw new ResponseStatusException(HttpStatus.CONFLICT,"该教学班尚未配置成绩权重");
  BigDecimal us=score(usualScore,"平时成绩"),ms=score(midtermScore,"期中成绩"),fs=score(finalScore,"期末成绩");
  BigDecimal total=null,point=null;
  if(us!=null&&ms!=null&&fs!=null){
   total=us.multiply((BigDecimal)info[1]).add(ms.multiply((BigDecimal)info[2])).add(fs.multiply((BigDecimal)info[3]))
    .divide(BigDecimal.valueOf(100),2,RoundingMode.HALF_UP);
   double t=total.doubleValue();
   double gp=t<60?0:Math.min(5,(t-50)/10);
   point=BigDecimal.valueOf(gp).setScale(2,RoundingMode.HALF_UP);
  }
  List<?> existing=em.createNativeQuery("SELECT grade_id FROM grades WHERE enrollment_id=:id").setParameter("id",enrollmentId).getResultList();
  if(existing.isEmpty()){
   em.createNativeQuery("INSERT INTO grades(enrollment_id,usual_score,midterm_score,final_score,total_score,grade_point) VALUES("+enrollmentId+","+lit(us)+","+lit(ms)+","+lit(fs)+","+lit(total)+","+lit(point)+")").executeUpdate();
  }else{
   em.createNativeQuery("UPDATE grades SET usual_score="+lit(us)+",midterm_score="+lit(ms)+",final_score="+lit(fs)+",total_score="+lit(total)+",grade_point="+lit(point)+" WHERE enrollment_id="+enrollmentId).executeUpdate();
  }
  Long gradeId=((Number)em.createNativeQuery("SELECT grade_id FROM grades WHERE enrollment_id=:id").setParameter("id",enrollmentId).getSingleResult()).longValue();
  Map<String,Object> out=new LinkedHashMap<>();
  out.put("gradeId",gradeId);out.put("enrollmentId",enrollmentId);
  out.put("usualScore",us);out.put("midtermScore",ms);out.put("finalScore",fs);
  out.put("totalScore",total);out.put("gradePoint",point);
  return out;
 }
}
