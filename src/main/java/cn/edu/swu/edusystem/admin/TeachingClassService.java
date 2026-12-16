package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
public class TeachingClassService {
    @PersistenceContext private EntityManager em;
    private static final Set<String> STATUS = Set.of(
            "pending", "registration_open", "in_progress", "completed", "cancelled");
    private static final Set<String> ACTIVE_STATUS = Set.of("pending", "registration_open", "in_progress");
    /** 必修课类别：由管理员按行政班排课，学生不可自主选退。 */
    private static final Set<String> REQUIRED_CATEGORIES = Set.of("专业必修", "通识必修");

    public Map<String, Object> list(int page, int size, String academicYear, Integer semester, Long courseId, String keyword) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term")
                + (courseId == null ? "" : " AND tc.course_id=:courseId")
                + (keyword == null || keyword.isBlank() ? "" : " AND (c.course_name LIKE :kw OR tc.teaching_class_no LIKE :kw)");
        String from = " FROM teaching_classes tc JOIN courses c ON c.course_id=tc.course_id"
                + " LEFT JOIN majors am ON am.major_id=tc.admin_major_id" + where;
        String select = "SELECT tc.teaching_class_id,tc.teaching_class_no,c.course_id,c.course_no,c.course_name,"
                + "tc.academic_year,tc.term,tc.max_students,tc.class_status,"
                + "(SELECT COUNT(*) FROM enrollments en WHERE en.teaching_class_id=tc.teaching_class_id),"
                + "(SELECT GROUP_CONCAT(DISTINCT e.full_name ORDER BY e.full_name SEPARATOR '、')"
                + " FROM teaching_assignments ta JOIN employees e ON e.employee_id=ta.employee_id"
                + " WHERE ta.teaching_class_id=tc.teaching_class_id),"
                + "DATE_FORMAT(tc.created_at,'%Y-%m-%d %H:%i:%s'),"
                + "tc.admin_major_id,am.major_name,tc.admin_enrollment_year,tc.admin_class_name"
                + from + " ORDER BY tc.academic_year DESC,tc.term,tc.teaching_class_no LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*)" + from);
        bindFilters(q, count, academicYear, semester, courseId, keyword);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("teachingClassId", a[0]);
            m.put("teachingClassNo", a[1]);
            m.put("courseId", a[2]);
            m.put("courseNo", a[3]);
            m.put("courseName", a[4]);
            m.put("academicYear", a[5]);
            m.put("semester", a[6]);
            m.put("capacity", a[7]);
            m.put("classStatus", a[8]);
            m.put("enrolledCount", a[9]);
            m.put("teacherNames", a[10] == null ? "" : a[10]);
            m.put("createdAt", a[11]);
            m.put("adminMajorId", a[12]);
            m.put("adminMajorName", a[13]);
            m.put("adminEnrollmentYear", ReferenceService.yearValue(a[14]));
            m.put("adminClassName", a[15]);
            m.put("required", a[12] != null);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) count.getSingleResult()).longValue());
    }

    private void bindFilters(Object queryObject, Object countObject, String academicYear, Integer semester, Long courseId, String keyword) {
        var q = (jakarta.persistence.Query) queryObject;
        var count = (jakarta.persistence.Query) countObject;
        if (academicYear != null && !academicYear.isBlank()) {
            q.setParameter("year", academicYear);
            count.setParameter("year", academicYear);
        }
        if (semester != null) {
            q.setParameter("term", semester);
            count.setParameter("term", semester);
        }
        if (courseId != null) {
            q.setParameter("courseId", courseId);
            count.setParameter("courseId", courseId);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = "%" + keyword.trim() + "%";
            q.setParameter("kw", kw);
            count.setParameter("kw", kw);
        }
    }

    @Transactional
    public Map<String, Object> create(long courseId, String teachingClassNo, String academicYear,
                                      int semester, Integer capacity,
                                      Long adminMajorId, Integer adminEnrollmentYear, String adminClassName,
                                      List<Long> teacherIds) {
        CourseMeta meta = courseMeta(courseId);
        boolean required = REQUIRED_CATEGORIES.contains(meta.category());
        if (required) {
            if (adminMajorId == null || adminEnrollmentYear == null
                    || adminClassName == null || adminClassName.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "必修课需选择行政班（专业、入学年份、班级）");
            }
            if (!meta.majorIds().isEmpty() && !meta.majorIds().contains(adminMajorId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该课程不面向所选行政班的专业");
            }
            List<Long> studentIds = eligibleStudentIds(adminMajorId, adminEnrollmentYear, adminClassName);
            if (studentIds.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "所选行政班无可入班的学生");
            }
            if (AdminSupport.exists(em, "SELECT 1 FROM teaching_classes WHERE course_id=?1 AND academic_year=?2"
                            + " AND term=?3 AND admin_major_id=?4 AND admin_enrollment_year=?5 AND admin_class_name=?6"
                            + " AND class_status<>'cancelled'",
                    courseId, academicYear, semester, adminMajorId, adminEnrollmentYear, adminClassName)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该课程该学期已存在此行政班的教学班");
            }
            long id = insertTeachingClass(teachingClassNo, courseId, academicYear, semester, studentIds.size(),
                    adminMajorId, adminEnrollmentYear, adminClassName);
            for (Long sid : studentIds) {
                em.createNativeQuery("INSERT INTO enrollments(student_id,teaching_class_id) VALUES(?1,?2)")
                        .setParameter(1, sid).setParameter(2, id).executeUpdate();
            }
            applyTeachers(id, teacherIds);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("teachingClassId", id);
            result.put("teachingClassNo", teachingClassNo);
            result.put("courseId", courseId);
            result.put("status", "pending");
            result.put("capacity", studentIds.size());
            result.put("enrolledCount", studentIds.size());
            return result;
        }
        if (capacity == null || capacity < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "选修课教学班需设置容量");
        }
        long id = insertTeachingClass(teachingClassNo, courseId, academicYear, semester, capacity, null, null, null);
        applyTeachers(id, teacherIds);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("teachingClassId", id);
        result.put("teachingClassNo", teachingClassNo);
        result.put("courseId", courseId);
        result.put("status", "pending");
        return result;
    }

    private void applyTeachers(long classId, List<Long> teacherIds) {
        if (teacherIds == null || teacherIds.isEmpty()) {
            return;
        }
        java.util.LinkedHashSet<Long> unique = new java.util.LinkedHashSet<>();
        for (Long t : teacherIds) {
            if (t != null) {
                unique.add(t);
            }
        }
        for (Long tid : unique) {
            assignTeacherInternal(classId, tid);
        }
    }

    private void assignTeacherInternal(long classId, long employeeId) {
        List<?> teacher = em.createNativeQuery("SELECT employment_status FROM employees WHERE employee_id=?1")
                .setParameter(1, employeeId).getResultList();
        if (teacher.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教师档案不存在");
        }
        if (!"active".equals(teacher.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "离职教师不能分配任课");
        }
        List<?> account = em.createNativeQuery("SELECT account_status FROM users WHERE employee_id=?1 AND role='teacher'")
                .setParameter(1, employeeId).getResultList();
        if (account.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师尚未创建登录账号，不能分配任课");
        }
        if (!"active".equals(account.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师账号已停用，不能分配任课");
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM teaching_assignments WHERE teaching_class_id=?1 AND employee_id=?2",
                classId, employeeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师已分配到此教学班");
        }
        try {
            em.createNativeQuery("INSERT INTO teaching_assignments(employee_id,teaching_class_id) VALUES(?1,?2)")
                    .setParameter(1, employeeId).setParameter(2, classId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该教师已分配到此教学班");
        }
    }

    private long insertTeachingClass(String teachingClassNo, long courseId, String academicYear, int semester,
                                     long capacity, Long adminMajorId, Integer adminEnrollmentYear, String adminClassName) {
        try {
            em.createNativeQuery("INSERT INTO teaching_classes(teaching_class_no,course_id,academic_year,term,max_students,"
                            + "admin_major_id,admin_enrollment_year,admin_class_name) VALUES(?1,?2,?3,?4,?5,?6,?7,?8)")
                    .setParameter(1, teachingClassNo).setParameter(2, courseId).setParameter(3, academicYear)
                    .setParameter(4, semester).setParameter(5, capacity).setParameter(6, adminMajorId)
                    .setParameter(7, adminEnrollmentYear).setParameter(8, adminClassName).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "教学班编号已存在");
        }
        return AdminSupport.lastId(em);
    }

    private List<Long> eligibleStudentIds(long majorId, int enrollmentYear, String className) {
        List<Long> ids = new ArrayList<>();
        for (Object o : em.createNativeQuery("SELECT student_id FROM students"
                + " WHERE major_id=?1 AND enrollment_year=?2 AND class_name=?3 AND student_status='enrolled'")
                .setParameter(1, majorId).setParameter(2, enrollmentYear).setParameter(3, className)
                .getResultList()) {
            ids.add(((Number) o).longValue());
        }
        return ids;
    }

    private record CourseMeta(String category, Set<Long> majorIds) {}

    private CourseMeta courseMeta(long courseId) {
        List<?> rows = em.createNativeQuery("SELECT course_status,course_category FROM courses WHERE course_id=?1")
                .setParameter(1, courseId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程不存在");
        }
        Object[] a = (Object[]) rows.get(0);
        if (!"active".equals(a[0])) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程已停用，不能用于教学班");
        }
        Set<Long> majorIds = new java.util.LinkedHashSet<>();
        for (Object o : em.createNativeQuery("SELECT major_id FROM course_majors WHERE course_id=?1")
                .setParameter(1, courseId).getResultList()) {
            majorIds.add(((Number) o).longValue());
        }
        return new CourseMeta((String) a[1], majorIds);
    }

    @Transactional
    public Map<String, Object> update(long id, Long courseId, String teachingClassNo, String academicYear,
                                      Integer semester, Integer capacity, String status) {
        List<?> rows = em.createNativeQuery("SELECT course_id,max_students,class_status,academic_year,term,admin_major_id"
                + " FROM teaching_classes WHERE teaching_class_id=?1").setParameter(1, id).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        Object[] current = (Object[]) rows.get(0);
        if (status != null && !STATUS.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教学班状态无效");
        }
        // 未分配教师的教学班只能保持待开课（撤销除外）
        if (status != null && !"pending".equals(status) && !"cancelled".equals(status) && !hasTeacher(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "未分配教师的教学班只能为待开课状态");
        }
        // 未排课的教学班只能为待开课或已撤销
        if (status != null && !"pending".equals(status) && !"cancelled".equals(status) && !hasSchedule(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教学班未排课");
        }
        if (teachingClassNo != null && teachingClassNo.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教学班编号不能为空");
        }
        if (courseId != null) {
            requireActiveCourse(courseId);
            if (current[5] != null && courseId != ((Number) current[0]).longValue()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "必修课教学班不能更换课程");
            }
        }
        if (capacity != null) {
            long enrolled = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM enrollments WHERE teaching_class_id=?1")
                    .setParameter(1, id).getSingleResult()).longValue();
            if (capacity < enrolled) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "教学班容量不能小于已选人数");
            }
            if (AdminSupport.exists(em, "SELECT 1 FROM class_schedules cs JOIN classrooms r ON r.classroom_id=cs.classroom_id"
                    + " WHERE cs.teaching_class_id=?1 AND r.capacity<?2", id, capacity)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "已有排课教室容量小于新的教学班容量");
            }
        }
        boolean termChanged = (academicYear != null && !academicYear.equals(current[3]))
                || (semester != null && semester != ((Number) current[4]).intValue());
        if (termChanged && AdminSupport.exists(em, "SELECT 1 FROM class_schedules WHERE teaching_class_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有排课的教学班不能修改学年或学期，请先调整排课");
        }
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (courseId != null) { sets.add("course_id=?"); params.add(courseId); }
        if (teachingClassNo != null) { sets.add("teaching_class_no=?"); params.add(teachingClassNo); }
        if (academicYear != null) { sets.add("academic_year=?"); params.add(academicYear); }
        if (semester != null) { sets.add("term=?"); params.add(semester); }
        if (capacity != null) { sets.add("max_students=?"); params.add(capacity); }
        if (status != null) { sets.add("class_status=?"); params.add(status); }
        if (sets.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        params.add(id);
        try {
            var q = em.createNativeQuery("UPDATE teaching_classes SET " + String.join(",", sets)
                    + " WHERE teaching_class_id=?");
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "教学班编号已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM teaching_classes WHERE teaching_class_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        em.createNativeQuery("UPDATE teaching_classes SET class_status='cancelled' WHERE teaching_class_id=?1")
                .setParameter(1, id).executeUpdate();
        return Map.of("deleted", true, "id", id);
    }

    public Map<String, Object> teachers(long classId, int page, int size, String academicYear,
                                        Integer semester, Long courseId) {
        AdminSupport.validatePage(page, size);
        requireClass(classId);
        String where = " WHERE ta.teaching_class_id=:classId"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term")
                + (courseId == null ? "" : " AND tc.course_id=:courseId");
        String from = " FROM teaching_assignments ta JOIN teaching_classes tc ON tc.teaching_class_id=ta.teaching_class_id"
                + " JOIN employees e ON e.employee_id=ta.employee_id JOIN departments d ON d.department_id=e.department_id" + where;
        String select = "SELECT ta.teaching_assignment_id,ta.teaching_class_id,e.employee_id,e.employee_no,e.full_name,"
                + "d.department_name,e.employment_status,DATE_FORMAT(ta.created_at,'%Y-%m-%d %H:%i:%s')"
                + from + " ORDER BY e.employee_no LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("classId", classId)
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*)" + from).setParameter("classId", classId);
        if (academicYear != null && !academicYear.isBlank()) {
            q.setParameter("year", academicYear);
            count.setParameter("year", academicYear);
        }
        if (semester != null) {
            q.setParameter("term", semester);
            count.setParameter("term", semester);
        }
        if (courseId != null) {
            q.setParameter("courseId", courseId);
            count.setParameter("courseId", courseId);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("teachingAssignmentId", a[0]);
            m.put("teachingClassId", a[1]);
            m.put("employeeId", a[2]);
            m.put("employeeNo", a[3]);
            m.put("name", a[4]);
            m.put("departmentName", a[5]);
            m.put("employmentStatus", a[6]);
            m.put("createdAt", a[7]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) count.getSingleResult()).longValue());
    }

    @Transactional
    public Map<String, Object> assign(long classId, long employeeId) {
        String classStatus = requireClass(classId);
        if (!ACTIVE_STATUS.contains(classStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已结课或已撤销的教学班不能分配教师");
        }
        List<?> teacher = em.createNativeQuery("SELECT employment_status FROM employees WHERE employee_id=?1")
                .setParameter(1, employeeId).getResultList();
        if (teacher.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教师档案不存在");
        }
        if (!"active".equals(teacher.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "离职教师不能分配任课");
        }
        List<?> account = em.createNativeQuery("SELECT account_status FROM users WHERE employee_id=?1 AND role='teacher'")
                .setParameter(1, employeeId).getResultList();
        if (account.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师尚未创建登录账号，不能分配任课");
        }
        if (!"active".equals(account.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师账号已停用，不能分配任课");
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM teaching_assignments WHERE teaching_class_id=?1 AND employee_id=?2",
                classId, employeeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师已分配到此教学班");
        }
        if (teacherScheduleConflict(classId, employeeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师与现有排课存在时间冲突");
        }
        try {
            em.createNativeQuery("INSERT INTO teaching_assignments(employee_id,teaching_class_id) VALUES(?1,?2)")
                    .setParameter(1, employeeId).setParameter(2, classId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该教师已分配到此教学班");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("teachingAssignmentId", id);
        result.put("teachingClassId", classId);
        result.put("employeeId", employeeId);
        return result;
    }

    @Transactional
    public Map<String, Object> unassign(long classId, long employeeId) {
        String status = requireClass(classId);
        long teacherCount = ((Number) em.createNativeQuery(
                "SELECT COUNT(*) FROM teaching_assignments WHERE teaching_class_id=?1")
                .setParameter(1, classId).getSingleResult()).longValue();
        if (teacherCount <= 1 && !"pending".equals(status) && !"cancelled".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先将教学班改为待开课，再移除最后一名教师");
        }
        int changed = em.createNativeQuery("DELETE FROM teaching_assignments WHERE teaching_class_id=?1 AND employee_id=?2")
                .setParameter(1, classId).setParameter(2, employeeId).executeUpdate();
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "任课关系不存在");
        }
        return Map.of("deleted", true, "id", employeeId);
    }

    private boolean hasTeacher(long classId) {
        return AdminSupport.exists(em, "SELECT 1 FROM teaching_assignments WHERE teaching_class_id=?1", classId);
    }

    private boolean hasSchedule(long classId) {
        return AdminSupport.exists(em, "SELECT 1 FROM class_schedules WHERE teaching_class_id=?1", classId);
    }

    private String requireClass(long classId) {
        List<?> rows = em.createNativeQuery("SELECT class_status FROM teaching_classes WHERE teaching_class_id=?1")
                .setParameter(1, classId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教学班不存在");
        }
        return (String) rows.get(0);
    }

    private void requireActiveCourse(long courseId) {
        List<?> rows = em.createNativeQuery("SELECT course_status FROM courses WHERE course_id=?1")
                .setParameter(1, courseId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程不存在");
        }
        if (!"active".equals(rows.get(0))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "课程已停用，不能用于教学班");
        }
    }

    private boolean teacherScheduleConflict(long classId, long employeeId) {
        return AdminSupport.exists(em, "SELECT 1 FROM class_schedules cs"
                + " JOIN teaching_classes tc ON tc.teaching_class_id=cs.teaching_class_id"
                + " JOIN class_schedules other_cs ON other_cs.weekday=cs.weekday"
                + " AND other_cs.start_week<=cs.end_week AND other_cs.end_week>=cs.start_week"
                + " AND other_cs.start_period<=cs.end_period AND other_cs.end_period>=cs.start_period"
                + " JOIN teaching_classes other_tc ON other_tc.teaching_class_id=other_cs.teaching_class_id"
                + " AND other_tc.academic_year=tc.academic_year AND other_tc.term=tc.term"
                + " AND other_tc.teaching_class_id<>tc.teaching_class_id"
                + " JOIN teaching_assignments other_ta ON other_ta.teaching_class_id=other_cs.teaching_class_id"
                + " AND other_ta.employee_id=?2 WHERE cs.teaching_class_id=?1", classId, employeeId);
    }
}
