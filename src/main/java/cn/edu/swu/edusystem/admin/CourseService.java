package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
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
    private static final Set<String> STATUS = Set.of("active", "inactive");
    /** 课程类别固定枚举：专业必修、专业选修、通识必修、通识选修。 */
    private static final Set<String> CATEGORIES = Set.of("专业必修", "专业选修", "通识必修", "通识选修");

    public Map<String, Object> list(int page, int size, String keyword) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1" + (keyword == null || keyword.isBlank() ? ""
                : " AND (c.course_no LIKE CONCAT('%',:kw,'%') OR c.course_name LIKE CONCAT('%',:kw,'%'))");
        String from = " FROM courses c" + where;
        String select = "SELECT c.course_id,c.course_no,c.course_name,c.credits,c.total_hours,c.course_category,"
                + "c.course_status,DATE_FORMAT(c.created_at,'%Y-%m-%d %H:%i:%s')"
                + from + " ORDER BY c.course_id DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (keyword != null && !keyword.isBlank()) {
            q.setParameter("kw", keyword.trim());
            cq.setParameter("kw", keyword.trim());
        }
        List<Object[]> rows = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            rows.add(a);
            ids.add(((Number) a[0]).longValue());
        }
        Map<Long, List<Map<String, Object>>> majorsByCourse = loadMajors(ids);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object[] a : rows) {
            long courseId = ((Number) a[0]).longValue();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("courseId", courseId);
            m.put("courseNo", a[1]);
            m.put("name", a[2]);
            m.put("credits", a[3]);
            m.put("hours", a[4]);
            m.put("courseCategory", a[5]);
            List<Map<String, Object>> majors = majorsByCourse.getOrDefault(courseId, new ArrayList<>());
            List<Long> majorIds = new ArrayList<>();
            List<String> majorNames = new ArrayList<>();
            for (Map<String, Object> mm : majors) {
                majorIds.add((Long) mm.get("majorId"));
                majorNames.add((String) mm.get("majorName"));
            }
            m.put("majorIds", majorIds);
            m.put("majors", majors);
            m.put("majorNames", String.join("、", majorNames));
            m.put("courseStatus", a[6]);
            m.put("createdAt", a[7]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) cq.getSingleResult()).longValue());
    }

    /** 批量装载课程关联的专业，避免逐条查询。 */
    private Map<Long, List<Map<String, Object>>> loadMajors(List<Long> courseIds) {
        Map<Long, List<Map<String, Object>>> map = new LinkedHashMap<>();
        if (courseIds.isEmpty()) return map;
        var q = em.createNativeQuery("SELECT cm.course_id,cm.major_id,mm.major_name"
                + " FROM course_majors cm JOIN majors mm ON mm.major_id=cm.major_id"
                + " WHERE cm.course_id IN (:ids) ORDER BY cm.course_id,cm.major_id")
                .setParameter("ids", courseIds);
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            long courseId = ((Number) a[0]).longValue();
            long majorId = ((Number) a[1]).longValue();
            map.computeIfAbsent(courseId, k -> new ArrayList<>())
                    .add(Map.of("majorId", majorId, "majorName", a[2]));
        }
        return map;
    }

    @Transactional
    public Map<String, Object> create(String courseNo, String name, BigDecimal credits, Integer hours,
                                      String courseCategory, List<Long> majorIds) {
        if (courseCategory == null || !CATEGORIES.contains(courseCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类别无效，只能为专业必修、专业选修、通识必修、通识选修");
        }
        validateCreditsHours(credits, hours);
        List<Long> majors = normalizeMajors(majorIds);
        try {
            em.createNativeQuery("INSERT INTO courses(course_no,course_name,credits,total_hours,course_category)"
                    + " VALUES(?1,?2,?3,?4,?5)")
                    .setParameter(1, courseNo).setParameter(2, name).setParameter(3, credits)
                    .setParameter(4, hours).setParameter(5, courseCategory).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "课程编号已存在");
        }
        long id = AdminSupport.lastId(em);
        insertCourseMajors(id, majors);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("courseId", id);
        r.put("courseNo", courseNo);
        r.put("name", name);
        r.put("majorIds", majors);
        return r;
    }

    @Transactional
    public Map<String, Object> update(long id, String name, BigDecimal credits, Integer hours,
                                      String courseCategory, List<Long> majorIds, String courseStatus) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM courses WHERE course_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "课程不存在");
        }
        if (courseStatus != null && !courseStatus.isBlank() && !STATUS.contains(courseStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程状态无效");
        }
        if ("inactive".equals(courseStatus) && AdminSupport.exists(em,
                "SELECT 1 FROM teaching_classes WHERE course_id=?1 AND class_status<>'cancelled'", id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程存在未撤销的教学班，无法停用");
        }
        if (courseCategory != null && !courseCategory.isBlank() && !CATEGORIES.contains(courseCategory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程类别无效，只能为专业必修、专业选修、通识必修、通识选修");
        }
        if (credits != null || hours != null) validateCreditsHours(credits, hours);
        // majorIds 为 null 表示不修改专业关联；传入空列表表示清空（转为公共课）
        List<Long> majors = majorIds == null ? null : normalizeMajors(majorIds);
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (name != null && !name.isBlank()) { sets.add("course_name=?"); params.add(name); }
        if (credits != null) { sets.add("credits=?"); params.add(credits); }
        if (hours != null) { sets.add("total_hours=?"); params.add(hours); }
        if (courseCategory != null && !courseCategory.isBlank()) { sets.add("course_category=?"); params.add(courseCategory); }
        if (courseStatus != null && !courseStatus.isBlank()) { sets.add("course_status=?"); params.add(courseStatus); }
        if (sets.isEmpty() && majors == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        if (!sets.isEmpty()) {
            params.add(id);
            String sql = "UPDATE courses SET " + String.join(",", sets) + " WHERE course_id=?";
            try {
                var q = em.createNativeQuery(sql);
                for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
                q.executeUpdate();
            } catch (Exception e) {
                AdminSupport.rethrowDb(e, "课程编号已存在");
            }
        }
        if (majors != null) {
            em.createNativeQuery("DELETE FROM course_majors WHERE course_id=?1").setParameter(1, id).executeUpdate();
            insertCourseMajors(id, majors);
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

    /** 去重并校验每个专业均存在，返回规范化后的专业 ID 列表。 */
    private List<Long> normalizeMajors(List<Long> majorIds) {
        if (majorIds == null) return new ArrayList<>();
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long mid : majorIds) {
            if (mid == null) continue;
            if (!AdminSupport.exists(em, "SELECT 1 FROM majors WHERE major_id=?1", mid)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "专业不存在：" + mid);
            }
            distinct.add(mid);
        }
        return new ArrayList<>(distinct);
    }

    private void insertCourseMajors(long courseId, List<Long> majorIds) {
        for (Long mid : majorIds) {
            em.createNativeQuery("INSERT INTO course_majors(course_id,major_id) VALUES(?1,?2)")
                    .setParameter(1, courseId).setParameter(2, mid).executeUpdate();
        }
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
