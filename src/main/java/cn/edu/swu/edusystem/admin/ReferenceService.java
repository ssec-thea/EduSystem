package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Read-only reference data for admin forms (departments / majors). Not part of the 47-interface spec. */
@Service
public class ReferenceService {
    @PersistenceContext private EntityManager em;

    public List<Map<String, Object>> departments() {
        List<?> rows = em.createNativeQuery("SELECT department_id,department_no,department_name FROM departments ORDER BY department_no").getResultList();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("departmentId", a[0]);
            m.put("departmentNo", a[1]);
            m.put("departmentName", a[2]);
            items.add(m);
        }
        return items;
    }

    public List<Map<String, Object>> majors() {
        List<?> rows = em.createNativeQuery("SELECT m.major_id,m.major_no,m.major_name,m.department_id,d.department_name"
                + " FROM majors m JOIN departments d ON d.department_id=m.department_id ORDER BY m.major_no").getResultList();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("majorId", a[0]);
            m.put("majorNo", a[1]);
            m.put("majorName", a[2]);
            m.put("departmentId", a[3]);
            m.put("departmentName", a[4]);
            items.add(m);
        }
        return items;
    }

    /** 行政班：按 (专业, 入学年份, 班名) 聚合在读学生，供必修课建教学班时选择。 */
    public List<Map<String, Object>> administrativeClasses() {
        List<?> rows = em.createNativeQuery("SELECT s.major_id,m.major_no,m.major_name,s.enrollment_year,s.class_name,"
                + "COUNT(*) FROM students s JOIN majors m ON m.major_id=s.major_id"
                + " WHERE s.student_status='enrolled'"
                + " GROUP BY s.major_id,m.major_no,m.major_name,s.enrollment_year,s.class_name"
                + " ORDER BY m.major_no,s.enrollment_year,s.class_name").getResultList();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("majorId", a[0]);
            m.put("majorNo", a[1]);
            m.put("majorName", a[2]);
            m.put("enrollmentYear", yearValue(a[3]));
            m.put("className", a[4]);
            m.put("studentCount", a[5]);
            items.add(m);
        }
        return items;
    }

    /** YEAR 列经 JDBC 可能返回 Date/字符串，统一归一化为年份整数。 */
    static Integer yearValue(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        if (v instanceof java.sql.Date d) return d.toLocalDate().getYear();
        String s = v.toString();
        return Integer.parseInt(s.substring(0, Math.min(4, s.length())));
    }
}
