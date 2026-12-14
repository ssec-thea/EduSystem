package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CourseService {
    @PersistenceContext private EntityManager em;
    private static final Set<String> TYPES = Set.of("theory", "lab", "pe", "politics", "elective");
    private static final Set<String> STATUS = Set.of("active", "inactive");
    /** 课程类别固定枚举：专业必修、专业选修、通识必修、通识选修。 */
    private static final Set<String> CATEGORIES = Set.of("专业必修", "专业选修", "通识必修", "通识选修");

    public Map<String, Object> list(int page, int size, String keyword) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1" + (keyword == null || keyword.isBlank() ? ""
                : " AND (c.course_no LIKE CONCAT('%',:kw,'%') OR c.course_name LIKE CONCAT('%',:kw,'%'))");
        String from = " FROM courses c LEFT JOIN majors m ON m.major_id=c.major_id" + where;
        String select = "SELECT c.course_id,c.course_no,c.course_name,c.credits,c.total_hours,c.course_category,c.course_type,"
                + "c.major_id,m.major_no,m.major_name,c.course_status,DATE_FORMAT(c.created_at,'%Y-%m-%d %H:%i:%s')"
                + from + " ORDER BY c.course_id DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (keyword != null && !keyword.isBlank()) {
            q.setParameter("kw", keyword.trim());
            cq.setParameter("kw", keyword.trim());
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("courseId", a[0]);
            m.put("courseNo", a[1]);
            m.put("name", a[2]);
            m.put("credits", a[3]);
            m.put("hours", a[4]);
            m.put("courseCategory", a[5]);
            m.put("courseType", a[6]);
            m.put("majorId", a[7]);
            m.put("majorNo", a[8]);
            m.put("majorName", a[9]);
            m.put("courseStatus", a[10]);
            m.put("createdAt", a[11]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) cq.getSingleResult()).longValue());
    }

    @Transactional
    public Map<String, Object> create(String courseNo, String name, BigDecimal credits, Integer hours,
                                      String courseCategory, String courseType, Long majorId) {
        if (courseType == null || courseType.isBlank()) courseType = "theory";
        if (!TYPES.contains(courseType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类型无效");
        }
        if (courseCategory == null || !CATEGORIES.contains(courseCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类别无效，只能为专业必修、专业选修、通识必修、通识选修");
        }
        validateCreditsHours(credits, hours);
        if (majorId != null && !AdminSupport.exists(em, "SELECT 1 FROM majors WHERE major_id=?1", majorId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "专业不存在");
        }
        try {
            em.createNativeQuery("INSERT INTO courses(course_no,course_name,credits,total_hours,course_category,course_type,major_id)"
                    + " VALUES(?1,?2,?3,?4,?5,?6,?7)")
                    .setParameter(1, courseNo).setParameter(2, name).setParameter(3, credits)
                    .setParameter(4, hours).setParameter(5, courseCategory).setParameter(6, courseType)
                    .setParameter(7, majorId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "课程编号已存在");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("courseId", id);
        r.put("courseNo", courseNo);
        r.put("name", name);
        return r;
    }

    @Transactional
    public Map<String, Object> update(long id, String name, BigDecimal credits, Integer hours,
                                      String courseCategory, String courseType, Long majorId, String courseStatus) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM courses WHERE course_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在");
        }
        if (courseType != null && !courseType.isBlank() && !TYPES.contains(courseType)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类型无效");
        }
        if (courseStatus != null && !courseStatus.isBlank() && !STATUS.contains(courseStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程状态无效");
        }
        if (courseCategory != null && !courseCategory.isBlank() && !CATEGORIES.contains(courseCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类别无效，只能为专业必修、专业选修、通识必修、通识选修");
        }
        if (credits != null || hours != null) validateCreditsHours(credits, hours);
        if (majorId != null && !AdminSupport.exists(em, "SELECT 1 FROM majors WHERE major_id=?1", majorId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "专业不存在");
        }
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (name != null && !name.isBlank()) { sets.add("course_name=?"); params.add(name); }
        if (credits != null) { sets.add("credits=?"); params.add(credits); }
        if (hours != null) { sets.add("total_hours=?"); params.add(hours); }
        if (courseCategory != null && !courseCategory.isBlank()) { sets.add("course_category=?"); params.add(courseCategory); }
        if (courseType != null && !courseType.isBlank()) { sets.add("course_type=?"); params.add(courseType); }
        if (majorId != null) { sets.add("major_id=?"); params.add(majorId); }
        if (courseStatus != null && !courseStatus.isBlank()) { sets.add("course_status=?"); params.add(courseStatus); }
        if (sets.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        params.add(id);
        String sql = "UPDATE courses SET " + String.join(",", sets) + " WHERE course_id=?";
        try {
            var q = em.createNativeQuery(sql);
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "课程编号已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM courses WHERE course_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在");
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM teaching_classes WHERE course_id=?1 AND class_status<>'cancelled'", id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程存在未撤销的教学班，无法停用");
        }
        em.createNativeQuery("UPDATE courses SET course_status='inactive' WHERE course_id=?1").setParameter(1, id).executeUpdate();
        return Map.of("deleted", true, "id", id);
    }

    private void validateCreditsHours(BigDecimal credits, Integer hours) {
        if (credits != null && (credits.compareTo(BigDecimal.ZERO) <= 0 || credits.compareTo(new BigDecimal("99.9")) > 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学分必须大于 0 且不超过 99.9");
        }
        if (hours != null && (hours <= 0 || hours > 65535)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "总学时必须大于 0");
        }
    }
}
