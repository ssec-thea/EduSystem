package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamScheduleService {
    @PersistenceContext private EntityManager em;

    private static final String SELECT = "SELECT es.exam_schedule_id,es.exam_id,e.exam_no,e.exam_name,e.exam_type,"
            + "e.teaching_class_id,tc.teaching_class_no,c.course_no,c.course_name,tc.academic_year,tc.term,"
            + "es.classroom_id,r.classroom_no,r.building,r.capacity,"
            + "DATE_FORMAT(es.exam_date,'%Y-%m-%d'),TIME_FORMAT(es.start_time,'%H:%i'),"
            + "TIME_FORMAT(es.end_time,'%H:%i'),"
            + "(SELECT COUNT(*) FROM invigilators i WHERE i.exam_schedule_id=es.exam_schedule_id),"
            + "(SELECT COUNT(*) FROM exam_candidates ec WHERE ec.exam_schedule_id=es.exam_schedule_id),"
            + "DATE_FORMAT(es.created_at,'%Y-%m-%d %H:%i:%s')"
            + " FROM exam_schedules es JOIN exams e ON e.exam_id=es.exam_id"
            + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
            + " JOIN courses c ON c.course_id=tc.course_id"
            + " JOIN classrooms r ON r.classroom_id=es.classroom_id";

    public Map<String, Object> list(int page, int size, String academicYear, Integer semester) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term");
        var q = em.createNativeQuery(SELECT + where
                        + " ORDER BY es.exam_date DESC,es.start_time,tc.teaching_class_no LIMIT :lim OFFSET :off")
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*) FROM exam_schedules es"
                + " JOIN exams e ON e.exam_id=es.exam_id"
                + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id" + where);
        if (academicYear != null && !academicYear.isBlank()) {
            q.setParameter("year", academicYear);
            count.setParameter("year", academicYear);
        }
        if (semester != null) {
            q.setParameter("term", semester);
            count.setParameter("term", semester);
        }
        return AdminSupport.paged(mapRows(q.getResultList()), page, size,
                ((Number) count.getSingleResult()).longValue());
    }

    @Transactional
    public Map<String, Object> create(long examId, long classroomId, String examDate,
                                      String startTime, String endTime) {
        LocalDate date = parseDate(examDate);
        LocalTime startsAt = parseTime(startTime, "开始时间");
        LocalTime endsAt = parseTime(endTime, "结束时间");
        validateTime(startsAt, endsAt);
        long classId = requireExam(examId);
        requireUsableClassroom(classroomId, classId);
        validateRoomConflict(classroomId, date, startsAt, endsAt, null);
        try {
            em.createNativeQuery("INSERT INTO exam_schedules(exam_id,classroom_id,exam_date,start_time,end_time)"
                            + " VALUES(?1,?2,?3,?4,?5)")
                    .setParameter(1, examId).setParameter(2, classroomId).setParameter(3, date)
                    .setParameter(4, startsAt).setParameter(5, endsAt).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "考试安排已存在");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examScheduleId", id);
        result.put("examId", examId);
        result.put("classroomId", classroomId);
        result.put("examDate", date.toString());
        result.put("startTime", startsAt.toString());
        result.put("endTime", endsAt.toString());
        return result;
    }

    @Transactional
    public Map<String, Object> update(long id, Long examId, Long classroomId, String examDate,
                                      String startTime, String endTime) {
        List<?> rows = em.createNativeQuery("SELECT exam_id,classroom_id,exam_date,start_time,end_time"
                + " FROM exam_schedules WHERE exam_schedule_id=?1").setParameter(1, id).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试安排不存在");
        }
        if (examId == null && classroomId == null && examDate == null && startTime == null && endTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        Object[] current = (Object[]) rows.get(0);
        long targetExamId = examId == null ? ((Number) current[0]).longValue() : examId;
        long targetClassroomId = classroomId == null ? ((Number) current[1]).longValue() : classroomId;
        LocalDate targetDate = examDate == null ? asLocalDate(current[2]) : parseDate(examDate);
        LocalTime targetStart = startTime == null ? asLocalTime(current[3]) : parseTime(startTime, "开始时间");
        LocalTime targetEnd = endTime == null ? asLocalTime(current[4]) : parseTime(endTime, "结束时间");
        validateTime(targetStart, targetEnd);
        long classId = requireExam(targetExamId);
        requireUsableClassroom(targetClassroomId, classId);
        applyCandidateLimits(id, targetExamId, targetClassroomId);
        validateRoomConflict(targetClassroomId, targetDate, targetStart, targetEnd, id);
        try {
            em.createNativeQuery("UPDATE exam_schedules SET exam_id=?1,classroom_id=?2,exam_date=?3,"
                            + "start_time=?4,end_time=?5 WHERE exam_schedule_id=?6")
                    .setParameter(1, targetExamId).setParameter(2, targetClassroomId)
                    .setParameter(3, targetDate).setParameter(4, targetStart)
                    .setParameter(5, targetEnd).setParameter(6, id).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "考试安排已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM exam_schedules WHERE exam_schedule_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试安排不存在");
        }
        em.createNativeQuery("DELETE FROM exam_candidates WHERE exam_schedule_id=?1")
                .setParameter(1, id).executeUpdate();
        em.createNativeQuery("DELETE FROM invigilators WHERE exam_schedule_id=?1")
                .setParameter(1, id).executeUpdate();
        em.createNativeQuery("DELETE FROM exam_schedules WHERE exam_schedule_id=?1")
                .setParameter(1, id).executeUpdate();
        return Map.of("deleted", true, "id", id);
    }

    public Map<String, Object> invigilators(long scheduleId, int page, int size) {
        AdminSupport.validatePage(page, size);
        if (!AdminSupport.exists(em, "SELECT 1 FROM exam_schedules WHERE exam_schedule_id=?1", scheduleId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试安排不存在");
        }
        String base = " FROM invigilators i JOIN employees emp ON emp.employee_id=i.employee_id"
                + " JOIN departments d ON d.department_id=emp.department_id"
                + " WHERE i.exam_schedule_id=?1";
        List<?> rows = em.createNativeQuery("SELECT i.invigilator_id,i.employee_id,emp.employee_no,emp.full_name,"
                        + "emp.professional_title,d.department_name,emp.employment_status,"
                        + "DATE_FORMAT(i.created_at,'%Y-%m-%d %H:%i:%s')" + base
                        + " ORDER BY emp.employee_no LIMIT ?2 OFFSET ?3")
                .setParameter(1, scheduleId).setParameter(2, size)
                .setParameter(3, (page - 1) * size).getResultList();
        long total = ((Number) em.createNativeQuery("SELECT COUNT(*)" + base).setParameter(1, scheduleId)
                .getSingleResult()).longValue();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("invigilatorId", a[0]);
            m.put("employeeId", a[1]);
            m.put("employeeNo", a[2]);
            m.put("name", a[3]);
            m.put("professionalTitle", a[4]);
            m.put("departmentName", a[5]);
            m.put("employmentStatus", a[6]);
            m.put("createdAt", a[7]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, total);
    }

    @Transactional
    public Map<String, Object> addInvigilator(long scheduleId, long employeeId) {
        Object[] schedule = requireSchedule(scheduleId);
        if (!AdminSupport.exists(em, "SELECT 1 FROM employees WHERE employee_id=?1", employeeId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教师不存在");
        }
        Object status = em.createNativeQuery("SELECT employment_status FROM employees WHERE employee_id=?1")
                .setParameter(1, employeeId).getSingleResult();
        if ("resigned".equals(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "离职教师不能担任监考");
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM invigilators WHERE employee_id=?1 AND exam_schedule_id=?2",
                employeeId, scheduleId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师已分配本场监考");
        }
        boolean teacherBusy = !em.createNativeQuery("SELECT 1 FROM invigilators i"
                        + " JOIN exam_schedules other ON other.exam_schedule_id=i.exam_schedule_id"
                        + " WHERE i.employee_id=:employeeId AND other.exam_date=:examDate"
                        + " AND other.start_time<:endTime AND other.end_time>:startTime LIMIT 1")
                .setParameter("employeeId", employeeId).setParameter("examDate", schedule[0])
                .setParameter("startTime", schedule[1]).setParameter("endTime", schedule[2])
                .getResultList().isEmpty();
        if (teacherBusy) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教师在所选时间段已有其他监考安排");
        }
        try {
            em.createNativeQuery("INSERT INTO invigilators(employee_id,exam_schedule_id) VALUES(?1,?2)")
                    .setParameter(1, employeeId).setParameter(2, scheduleId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该教师已分配本场监考");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("invigilatorId", id);
        result.put("examScheduleId", scheduleId);
        result.put("employeeId", employeeId);
        return result;
    }

    @Transactional
    public Map<String, Object> removeInvigilator(long scheduleId, long employeeId) {
        int changed = em.createNativeQuery("DELETE FROM invigilators"
                        + " WHERE exam_schedule_id=?1 AND employee_id=?2")
                .setParameter(1, scheduleId).setParameter(2, employeeId).executeUpdate();
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "监考安排不存在");
        }
        return Map.of("deleted", true, "id", employeeId);
    }

    private List<Map<String, Object>> mapRows(List<?> rows) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("examScheduleId", a[0]);
            m.put("examId", a[1]);
            m.put("examNo", a[2]);
            m.put("examName", a[3]);
            m.put("examType", a[4]);
            m.put("teachingClassId", a[5]);
            m.put("teachingClassNo", a[6]);
            m.put("courseNo", a[7]);
            m.put("courseName", a[8]);
            m.put("academicYear", a[9]);
            m.put("semester", a[10]);
            m.put("classroomId", a[11]);
            m.put("classroomNo", a[12]);
            m.put("building", a[13]);
            m.put("roomCapacity", a[14]);
            m.put("examDate", a[15]);
            m.put("startTime", a[16]);
            m.put("endTime", a[17]);
            m.put("invigilatorCount", a[18]);
            m.put("candidateCount", a[19]);
            m.put("createdAt", a[20]);
            items.add(m);
        }
        return items;
    }

    private void validateTime(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试日期不能为空");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试日期格式应为 YYYY-MM-DD");
        }
    }

    private LocalTime parseTime(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "不能为空");
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "格式应为 HH:mm 或 HH:mm:ss");
        }
    }

    private LocalDate asLocalDate(Object value) {
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof LocalDate date) return date;
        return LocalDate.parse(String.valueOf(value));
    }

    private LocalTime asLocalTime(Object value) {
        if (value instanceof java.sql.Time time) return time.toLocalTime();
        if (value instanceof LocalTime time) return time;
        return LocalTime.parse(String.valueOf(value));
    }

    private long requireExam(long examId) {
        List<?> rows = em.createNativeQuery("SELECT teaching_class_id FROM exams WHERE exam_id=?1")
                .setParameter(1, examId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试不存在");
        }
        return ((Number) rows.get(0)).longValue();
    }

    private void requireUsableClassroom(long classroomId, long classId) {
        List<?> rows = em.createNativeQuery("SELECT capacity,classroom_status FROM classrooms WHERE classroom_id=?1")
                .setParameter(1, classroomId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教室不存在");
        }
        Object[] room = (Object[]) rows.get(0);
        if (!"available".equals(room[1])) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "教室已停用，不能安排考试");
        }
        long enrolled = AdminSupport.count(em, "SELECT COUNT(*) FROM enrollments WHERE teaching_class_id=" + classId);
        if (((Number) room[0]).intValue() < enrolled) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "考场容量小于该教学班已选人数");
        }
    }

    /** 修改时如果已分配考生，考场容量不得小于该安排现有考生数。 */
    private void applyCandidateLimits(long scheduleId, long examId, long classroomId) {
        long candidates = AdminSupport.count(em, "SELECT COUNT(*) FROM exam_candidates"
                + " WHERE exam_schedule_id=" + scheduleId);
        if (candidates == 0) {
            return;
        }
        if (examId != ((Number) em.createNativeQuery("SELECT exam_id FROM exam_schedules"
                + " WHERE exam_schedule_id=" + scheduleId).getSingleResult()).longValue()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该安排已分配考生，不能改挂其他考试");
        }
        int capacity = ((Number) em.createNativeQuery("SELECT capacity FROM classrooms WHERE classroom_id="
                + classroomId).getSingleResult()).intValue();
        if (capacity < candidates) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "考场容量小于该安排已分配考生数");
        }
    }

    private void validateRoomConflict(long classroomId, LocalDate date, LocalTime start, LocalTime end,
                                      Long excludeId) {
        boolean conflict = !em.createNativeQuery("SELECT 1 FROM exam_schedules es"
                        + " WHERE es.classroom_id=:classroomId AND es.exam_date=:examDate"
                        + " AND es.start_time<:endTime AND es.end_time>:startTime"
                        + " AND (:excludeId=0 OR es.exam_schedule_id<>:excludeId) LIMIT 1")
                .setParameter("classroomId", classroomId).setParameter("examDate", date)
                .setParameter("startTime", start).setParameter("endTime", end)
                .setParameter("excludeId", excludeId == null ? 0 : excludeId)
                .getResultList().isEmpty();
        if (conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教室在所选时间段已有考试安排");
        }
    }

    /** 读取安排的时间与教室信息，用于监考时间冲突校验。 */
    private Object[] requireSchedule(long scheduleId) {
        List<?> rows = em.createNativeQuery("SELECT exam_date,start_time,end_time,classroom_id"
                + " FROM exam_schedules WHERE exam_schedule_id=?1").setParameter(1, scheduleId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试安排不存在");
        }
        Object[] row = (Object[]) rows.get(0);
        return new Object[]{asLocalDate(row[0]), asLocalTime(row[1]), asLocalTime(row[2])};
    }
}
