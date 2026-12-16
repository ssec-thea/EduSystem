package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PersonService {
    @PersistenceContext private EntityManager em;
    private final PasswordEncoder encoder;
    public PersonService(PasswordEncoder encoder) { this.encoder = encoder; }

    private static final Set<String> GENDERS = Set.of("male", "female");
    private static final Set<String> EMP_STATUS = Set.of("active", "resigned");
    private static final Set<String> STU_STATUS = Set.of("enrolled", "suspended", "graduated", "withdrawn");
    private static final Set<String> ACC_STATUS = Set.of("active", "disabled");

    // ---------------- Teachers ----------------
    public Map<String, Object> teachers(int page, int size, String keyword, boolean unlinked) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1" + (keyword == null || keyword.isBlank() ? ""
                : " AND (e.employee_no LIKE CONCAT('%',:kw,'%') OR e.full_name LIKE CONCAT('%',:kw,'%'))")
                + (unlinked ? " AND u.user_id IS NULL" : "");
        String from = " FROM employees e JOIN departments d ON d.department_id=e.department_id"
                + " LEFT JOIN users u ON u.employee_id=e.employee_id" + where;
        String select = "SELECT e.employee_id,e.employee_no,e.full_name,e.gender,e.job_title,e.phone,e.professional_title,"
                + "e.employment_status,e.department_id,d.department_no,d.department_name,u.user_id,u.username,u.account_status,e.national_id"
                + from + " ORDER BY e.employee_id DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (keyword != null && !keyword.isBlank()) { q.setParameter("kw", keyword.trim()); cq.setParameter("kw", keyword.trim()); }
        return AdminSupport.paged(mapTeachers(q.getResultList()), page, size, ((Number) cq.getSingleResult()).longValue());
    }

    private List<Map<String, Object>> mapTeachers(List<?> rows) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("employeeId", a[0]); m.put("employeeNo", a[1]); m.put("name", a[2]); m.put("gender", a[3]);
            m.put("jobTitle", a[4]); m.put("phone", a[5]); m.put("professionalTitle", a[6]);
            m.put("employmentStatus", a[7]); m.put("departmentId", a[8]); m.put("departmentNo", a[9]); m.put("departmentName", a[10]);
            m.put("userId", a[11]); m.put("username", a[12]); m.put("accountStatus", a[13]); m.put("nationalId", a[14]);
            items.add(m);
        }
        return items;
    }

    @Transactional
    public Map<String, Object> createTeacher(String employeeNo, String name, String gender, Long departmentId,
                                             String jobTitle, String phone, String professionalTitle, String nationalId) {
        requireGender(gender);
        nationalId = normalizeNationalId(nationalId);
        if (!AdminSupport.exists(em, "SELECT 1 FROM departments WHERE department_id=?1", departmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "院系不存在");
        }
        try {
            em.createNativeQuery("INSERT INTO employees(employee_no,full_name,gender,national_id,job_title,phone,professional_title,department_id)"
                    + " VALUES(?1,?2,?3,?4,?5,?6,?7,?8)")
                    .setParameter(1, employeeNo).setParameter(2, name).setParameter(3, gender).setParameter(4, nationalId)
                    .setParameter(5, jobTitle).setParameter(6, phone).setParameter(7, professionalTitle).setParameter(8, departmentId)
                    .executeUpdate();
            long eid = AdminSupport.lastId(em);
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("employeeId", eid); r.put("employeeNo", employeeNo); r.put("name", name);
            return r;
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "工号或身份证号已存在");
            return null;
        }
    }

    @Transactional
    public Map<String, Object> updateTeacher(long id, String name, String gender, Long departmentId, String jobTitle,
                                             String phone, String professionalTitle, String nationalId, String employmentStatus) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM employees WHERE employee_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教师档案不存在");
        }
        if (gender != null && !gender.isBlank()) requireGender(gender);
        if (employmentStatus != null && !employmentStatus.isBlank() && !EMP_STATUS.contains(employmentStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "在职状态无效");
        }
        if (departmentId != null && !AdminSupport.exists(em, "SELECT 1 FROM departments WHERE department_id=?1", departmentId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "院系不存在");
        }
        if (nationalId != null) nationalId = normalizeNationalId(nationalId);
        if ("resigned".equals(employmentStatus)) {
            String reason = activeAssignmentReason(id);
            if (reason != null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
            }
        }
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (name != null && !name.isBlank()) { sets.add("full_name=?"); params.add(name); }
        if (gender != null && !gender.isBlank()) { sets.add("gender=?"); params.add(gender); }
        if (departmentId != null) { sets.add("department_id=?"); params.add(departmentId); }
        if (jobTitle != null) { sets.add("job_title=?"); params.add(jobTitle); }
        if (phone != null) { sets.add("phone=?"); params.add(phone); }
        if (professionalTitle != null) { sets.add("professional_title=?"); params.add(professionalTitle); }
        if (nationalId != null) { sets.add("national_id=?"); params.add(nationalId); }
        if (employmentStatus != null && !employmentStatus.isBlank()) { sets.add("employment_status=?"); params.add(employmentStatus); }
        if (sets.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        params.add(id);
        try {
            var q = em.createNativeQuery("UPDATE employees SET " + String.join(",", sets) + " WHERE employee_id=?");
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "工号或身份证号已存在");
        }
        if (employmentStatus != null && !employmentStatus.isBlank()) {
            syncTeacherAccount(id, "resigned".equals(employmentStatus) ? "disabled" : "active");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> deleteTeacher(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM employees WHERE employee_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教师档案不存在");
        }
        String reason = activeAssignmentReason(id);
        if (reason != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
        }
        em.createNativeQuery("UPDATE employees SET employment_status='resigned' WHERE employee_id=?1").setParameter(1, id).executeUpdate();
        syncTeacherAccount(id, "disabled");
        return Map.of("deleted", true, "id", id);
    }

    /** 教师仍有未结束的任课或未来的监考安排时，不允许离职/停用账号。返回冲突原因，无冲突返回 null。 */
    private String activeAssignmentReason(long employeeId) {
        boolean teaching = AdminSupport.exists(em,
                "SELECT 1 FROM teaching_assignments ta JOIN teaching_classes tc ON tc.teaching_class_id=ta.teaching_class_id"
                        + " WHERE ta.employee_id=?1 AND tc.class_status IN ('pending','registration_open','in_progress')", employeeId);
        if (teaching) {
            return "该教师仍有未结束的任课教学班，请先调整任课安排";
        }
        boolean invigilating = AdminSupport.exists(em,
                "SELECT 1 FROM invigilators iv JOIN exam_schedules es ON es.exam_schedule_id=iv.exam_schedule_id"
                        + " WHERE iv.employee_id=?1 AND es.exam_date >= CURDATE()", employeeId);
        if (invigilating) {
            return "该教师仍有未进行的监考安排，请先调整监考安排";
        }
        return null;
    }

    private void syncTeacherAccount(long employeeId, String status) {
        em.createNativeQuery("UPDATE users SET account_status=?1 WHERE employee_id=?2")
                .setParameter(1, status).setParameter(2, employeeId).executeUpdate();
        if ("disabled".equals(status)) revokeSessionsByEmployee(employeeId);
    }

    private void revokeSessionsByEmployee(long employeeId) {
        em.createNativeQuery("UPDATE auth_sessions s JOIN users u ON u.user_id=s.user_id"
                + " SET s.revoked_at=NOW() WHERE u.employee_id=?1 AND s.revoked_at IS NULL")
                .setParameter(1, employeeId).executeUpdate();
    }

    // ---------------- Students ----------------
    public Map<String, Object> students(int page, int size, String keyword, boolean unlinked) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1" + (keyword == null || keyword.isBlank() ? ""
                : " AND (s.student_no LIKE CONCAT('%',:kw,'%') OR s.full_name LIKE CONCAT('%',:kw,'%'))")
                + (unlinked ? " AND u.user_id IS NULL" : "");
        String from = " FROM students s JOIN majors m ON m.major_id=s.major_id JOIN departments d ON d.department_id=m.department_id"
                + " LEFT JOIN users u ON u.student_id=s.student_id" + where;
        String select = "SELECT s.student_id,s.student_no,s.full_name,s.gender,s.phone,CAST(s.enrollment_year AS SIGNED),s.class_name,s.student_status,"
                + "s.major_id,m.major_no,m.major_name,d.department_id,d.department_no,d.department_name,u.user_id,u.username,u.account_status,s.national_id"
                + from + " ORDER BY s.student_id DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (keyword != null && !keyword.isBlank()) { q.setParameter("kw", keyword.trim()); cq.setParameter("kw", keyword.trim()); }
        return AdminSupport.paged(mapStudents(q.getResultList()), page, size, ((Number) cq.getSingleResult()).longValue());
    }

    private List<Map<String, Object>> mapStudents(List<?> rows) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("studentId", a[0]); m.put("studentNo", a[1]); m.put("name", a[2]); m.put("gender", a[3]);
            m.put("phone", a[4]); m.put("enrollmentYear", a[5]); m.put("className", a[6]); m.put("studentStatus", a[7]);
            m.put("majorId", a[8]); m.put("majorNo", a[9]); m.put("majorName", a[10]);
            m.put("departmentId", a[11]); m.put("departmentNo", a[12]); m.put("departmentName", a[13]);
            m.put("userId", a[14]); m.put("username", a[15]); m.put("accountStatus", a[16]); m.put("nationalId", a[17]);
            items.add(m);
        }
        return items;
    }

    @Transactional
    public Map<String, Object> createStudent(String studentNo, String name, String gender, Long majorId,
                                             Integer enrollmentYear, String className, String phone, String nationalId) {
        requireGender(gender);
        validateYear(enrollmentYear);
        nationalId = normalizeNationalId(nationalId);
        if (!AdminSupport.exists(em, "SELECT 1 FROM majors WHERE major_id=?1", majorId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "专业不存在");
        }
        long sid;
        try {
            em.createNativeQuery("INSERT INTO students(student_no,full_name,gender,national_id,phone,enrollment_year,class_name,major_id)"
                    + " VALUES(?1,?2,?3,?4,?5,?6,?7,?8)")
                    .setParameter(1, studentNo).setParameter(2, name).setParameter(3, gender).setParameter(4, nationalId)
                    .setParameter(5, phone).setParameter(6, enrollmentYear).setParameter(7, className).setParameter(8, majorId)
                    .executeUpdate();
            sid = AdminSupport.lastId(em);
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "学号或身份证号已存在");
            return null;
        }
        autoEnrollRequired(sid, majorId, enrollmentYear, className);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("studentId", sid); r.put("studentNo", studentNo); r.put("name", name);
        return r;
    }

    /** 新增学生时，自动加入其行政班已开设的必修课教学班，并同步容量与名单一致。 */
    private void autoEnrollRequired(long studentId, long majorId, int enrollmentYear, String className) {
        if (className == null || className.isBlank()) return;
        List<?> rows = em.createNativeQuery("SELECT teaching_class_id FROM teaching_classes"
                        + " WHERE admin_major_id=?1 AND admin_enrollment_year=?2 AND admin_class_name=?3"
                        + " AND class_status IN ('pending','registration_open','in_progress')")
                .setParameter(1, majorId).setParameter(2, enrollmentYear).setParameter(3, className)
                .getResultList();
        if (rows.isEmpty()) {
            // 档案专业与行政班不一致时，行政班才是教学班的开设单位，退回按年级 + 行政班匹配
            rows = em.createNativeQuery("SELECT teaching_class_id FROM teaching_classes"
                            + " WHERE admin_enrollment_year=?1 AND admin_class_name=?2"
                            + " AND class_status IN ('pending','registration_open','in_progress')")
                    .setParameter(1, enrollmentYear).setParameter(2, className)
                    .getResultList();
        }
        for (Object o : rows) {
            long tcId = ((Number) o).longValue();
            if (AdminSupport.exists(em, "SELECT 1 FROM enrollments WHERE student_id=?1 AND teaching_class_id=?2",
                    studentId, tcId)) {
                continue;
            }
            em.createNativeQuery("INSERT INTO enrollments(student_id,teaching_class_id) VALUES(?1,?2)")
                    .setParameter(1, studentId).setParameter(2, tcId).executeUpdate();
            em.createNativeQuery("UPDATE teaching_classes SET max_students=max_students+1 WHERE teaching_class_id=?1")
                    .setParameter(1, tcId).executeUpdate();
        }
    }

    @Transactional
    public Map<String, Object> updateStudent(long id, String name, String gender, Long majorId, String phone,
                                             String nationalId, String className, Integer enrollmentYear, String studentStatus) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM students WHERE student_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学生档案不存在");
        }
        if (gender != null && !gender.isBlank()) requireGender(gender);
        if (studentStatus != null && !studentStatus.isBlank() && !STU_STATUS.contains(studentStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学籍状态无效");
        }
        if (majorId != null && !AdminSupport.exists(em, "SELECT 1 FROM majors WHERE major_id=?1", majorId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "专业不存在");
        }
        if (enrollmentYear != null) validateYear(enrollmentYear);
        if (nationalId != null) nationalId = normalizeNationalId(nationalId);
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (name != null && !name.isBlank()) { sets.add("full_name=?"); params.add(name); }
        if (gender != null && !gender.isBlank()) { sets.add("gender=?"); params.add(gender); }
        if (majorId != null) { sets.add("major_id=?"); params.add(majorId); }
        if (phone != null) { sets.add("phone=?"); params.add(phone); }
        if (nationalId != null) { sets.add("national_id=?"); params.add(nationalId); }
        if (className != null && !className.isBlank()) { sets.add("class_name=?"); params.add(className); }
        if (enrollmentYear != null) { sets.add("enrollment_year=?"); params.add(enrollmentYear); }
        if (studentStatus != null && !studentStatus.isBlank()) { sets.add("student_status=?"); params.add(studentStatus); }
        if (sets.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        params.add(id);
        try {
            var q = em.createNativeQuery("UPDATE students SET " + String.join(",", sets) + " WHERE student_id=?");
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "学号或身份证号已存在");
        }
        if (studentStatus != null && !studentStatus.isBlank()) {
            syncStudentAccount(id, "enrolled".equals(studentStatus) ? "active" : "disabled");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> deleteStudent(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM students WHERE student_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "学生档案不存在");
        }
        em.createNativeQuery("UPDATE students SET student_status='withdrawn' WHERE student_id=?1").setParameter(1, id).executeUpdate();
        syncStudentAccount(id, "disabled");
        return Map.of("deleted", true, "id", id);
    }

    private void syncStudentAccount(long studentId, String status) {
        em.createNativeQuery("UPDATE users SET account_status=?1 WHERE student_id=?2")
                .setParameter(1, status).setParameter(2, studentId).executeUpdate();
        if ("disabled".equals(status)) {
            em.createNativeQuery("UPDATE auth_sessions s JOIN users u ON u.user_id=s.user_id"
                    + " SET s.revoked_at=NOW() WHERE u.student_id=?1 AND s.revoked_at IS NULL")
                    .setParameter(1, studentId).executeUpdate();
        }
    }

    // ---------------- User accounts ----------------
    public Map<String, Object> users(int page, int size, String role, String keyword) {
        AdminSupport.validatePage(page, size);
        if (role != null && !role.isBlank() && !Set.of("admin", "student", "teacher").contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "角色筛选无效");
        }
        boolean byName = keyword != null && !keyword.isBlank();
        String where = " WHERE 1=1" + (role == null || role.isBlank() ? "" : " AND u.role=:r")
                + (byName ? " AND (u.username LIKE :kw OR s.full_name LIKE :kw OR e.full_name LIKE :kw)" : "");
        String from = " FROM users u LEFT JOIN students s ON s.student_id=u.student_id"
                + " LEFT JOIN employees e ON e.employee_id=u.employee_id" + where;
        String select = "SELECT u.user_id,u.username,u.role,u.account_status,u.student_id,u.employee_id,"
                + "COALESCE(s.full_name,e.full_name,u.username),DATE_FORMAT(u.created_at,'%Y-%m-%d %H:%i:%s'),"
                + "s.student_status,e.employment_status"
                + from + " ORDER BY u.user_id DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (role != null && !role.isBlank()) { q.setParameter("r", role); cq.setParameter("r", role); }
        if (byName) {
            String kw = "%" + keyword.trim() + "%";
            q.setParameter("kw", kw);
            cq.setParameter("kw", kw);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("userId", a[0]); m.put("username", a[1]); m.put("role", a[2]); m.put("accountStatus", a[3]);
            m.put("studentId", a[4]); m.put("employeeId", a[5]); m.put("displayName", a[6]); m.put("createdAt", a[7]);
            m.put("studentStatus", a[8]); m.put("employmentStatus", a[9]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) cq.getSingleResult()).longValue());
    }

    @Transactional
    public Map<String, Object> createUser(String username, String password, String role, Long studentId, Long employeeId) {
        if (!Set.of("admin", "student", "teacher").contains(role)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "角色无效");
        }
        validateAccount(username, password);
        if ("admin".equals(role)) {
            if (studentId != null || employeeId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "管理员账号无需关联档案");
            }
        } else if ("student".equals(role)) {
            if (studentId == null || employeeId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学生账号必须且只能关联学生档案");
            }
            if (!AdminSupport.exists(em, "SELECT 1 FROM students WHERE student_id=?1", studentId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学生档案不存在");
            }
            if (AdminSupport.exists(em, "SELECT 1 FROM users WHERE student_id=?1", studentId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该学生档案已关联账号");
            }
        } else {
            if (employeeId == null || studentId != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教师账号必须且只能关联教师档案");
            }
            if (!AdminSupport.exists(em, "SELECT 1 FROM employees WHERE employee_id=?1", employeeId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教师档案不存在");
            }
            if (AdminSupport.exists(em, "SELECT 1 FROM users WHERE employee_id=?1", employeeId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师档案已关联账号");
            }
        }
        try {
            em.createNativeQuery("INSERT INTO users(username,password_hash,role,account_status,student_id,employee_id)"
                    + " VALUES(?1,?2,?3,'active',?4,?5)")
                    .setParameter(1, username).setParameter(2, encoder.encode(password)).setParameter(3, role)
                    .setParameter(4, studentId).setParameter(5, employeeId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "登录账号已存在");
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("userId", AdminSupport.lastId(em)); r.put("username", username); r.put("role", role);
        return r;
    }

    @Transactional
    public Map<String, Object> setStatus(long currentUserId, long userId, String status) {
        if (!ACC_STATUS.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "账号状态无效");
        }
        if (!AdminSupport.exists(em, "SELECT 1 FROM users WHERE user_id=?1", userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "用户账号不存在");
        }
        if (userId == currentUserId && "disabled".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "不能停用当前登录的管理员账号");
        }
        if ("active".equals(status)) {
            List<?> student = em.createNativeQuery("SELECT s.student_status FROM users u"
                    + " JOIN students s ON s.student_id=u.student_id WHERE u.user_id=?1 AND u.role='student'")
                    .setParameter(1, userId).getResultList();
            if (!student.isEmpty() && !"enrolled".equals(student.get(0))) {
                String label = switch (String.valueOf(student.get(0))) {
                    case "suspended" -> "休学";
                    case "graduated" -> "已毕业";
                    case "withdrawn" -> "退学";
                    default -> String.valueOf(student.get(0));
                };
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该学生学籍状态为" + label + "，不能启用账号");
            }
            List<?> teacher = em.createNativeQuery("SELECT e.employment_status FROM users u"
                    + " JOIN employees e ON e.employee_id=u.employee_id WHERE u.user_id=?1 AND u.role='teacher'")
                    .setParameter(1, userId).getResultList();
            if (!teacher.isEmpty() && !"active".equals(teacher.get(0))) {
                String label = "resigned".equals(String.valueOf(teacher.get(0))) ? "离职" : String.valueOf(teacher.get(0));
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师在职状态为" + label + "，不能启用账号");
            }
        }
        if ("disabled".equals(status)) {
            List<?> teacher = em.createNativeQuery("SELECT employee_id FROM users WHERE user_id=?1 AND role='teacher' AND employee_id IS NOT NULL")
                    .setParameter(1, userId).getResultList();
            if (!teacher.isEmpty()) {
                String reason = activeAssignmentReason(((Number) teacher.get(0)).longValue());
                if (reason != null) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, reason);
                }
            }
        }
        em.createNativeQuery("UPDATE users SET account_status=?1 WHERE user_id=?2")
                .setParameter(1, status).setParameter(2, userId).executeUpdate();
        if ("disabled".equals(status)) {
            em.createNativeQuery("UPDATE auth_sessions SET revoked_at=NOW() WHERE user_id=?1 AND revoked_at IS NULL")
                    .setParameter(1, userId).executeUpdate();
        }
        return Map.of("userId", userId, "status", status);
    }

    @Transactional
    public Map<String, Object> resetPassword(long userId, String newPassword) {
        validateAccount("x", newPassword); // only password policy
        if (!AdminSupport.exists(em, "SELECT 1 FROM users WHERE user_id=?1", userId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "用户账号不存在");
        }
        em.createNativeQuery("UPDATE users SET password_hash=?1 WHERE user_id=?2")
                .setParameter(1, encoder.encode(newPassword)).setParameter(2, userId).executeUpdate();
        em.createNativeQuery("UPDATE auth_sessions SET revoked_at=NOW() WHERE user_id=?1 AND revoked_at IS NULL")
                .setParameter(1, userId).executeUpdate();
        return Map.of("userId", userId, "passwordUpdated", true);
    }

    // ---------------- validators ----------------
    private void requireGender(String gender) {
        if (gender == null || !GENDERS.contains(gender)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "性别必须为 male 或 female");
        }
    }

    private void validateAccount(String username, String password) {
        if (username == null || username.isBlank() || username.length() > 30) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "登录账号无效");
        }
        if (password == null || password.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "密码至少 6 位");
        }
    }

    private void validateYear(Integer year) {
        if (year == null || year < 2000 || year > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "入学年份无效");
        }
    }

    private String normalizeNationalId(String nationalId) {
        if (nationalId == null || nationalId.isBlank()) return null;
        if (nationalId.length() != 18) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "身份证号必须为 18 位");
        }
        return nationalId;
    }
}
