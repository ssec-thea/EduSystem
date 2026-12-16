package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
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
public class ScheduleService {
    @PersistenceContext private EntityManager em;
    private static final Set<String> SCHEDULABLE_STATUS = Set.of("pending", "registration_open", "in_progress");
    private static final Set<String> REQUIRED_CATEGORIES = Set.of("专业必修", "通识必修");
    private static final String SELECT = "SELECT cs.class_schedule_id,cs.teaching_class_id,tc.teaching_class_no,"
            + "c.course_no,c.course_name,tc.academic_year,tc.term,cs.classroom_id,r.classroom_no,r.building,r.capacity,"
            + "cs.weekday,cs.start_period,cs.end_period,cs.start_week,cs.end_week,"
            + "TIME_FORMAT(cs.start_time,'%H:%i'),TIME_FORMAT(cs.end_time,'%H:%i'),"
            + "(SELECT GROUP_CONCAT(DISTINCT e.full_name ORDER BY e.full_name SEPARATOR '、')"
            + " FROM teaching_assignments ta JOIN employees e ON e.employee_id=ta.employee_id"
            + " WHERE ta.teaching_class_id=tc.teaching_class_id),DATE_FORMAT(cs.created_at,'%Y-%m-%d %H:%i:%s')"
            + " FROM class_schedules cs JOIN teaching_classes tc ON tc.teaching_class_id=cs.teaching_class_id"
            + " JOIN courses c ON c.course_id=tc.course_id JOIN classrooms r ON r.classroom_id=cs.classroom_id";

    public Map<String, Object> list(int page, int size, String academicYear, Integer semester, String keyword) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term")
                + (keyword == null || keyword.isBlank() ? "" : " AND (c.course_name LIKE :kw OR tc.teaching_class_no LIKE :kw)");
        var q = em.createNativeQuery(SELECT + where
                        + " ORDER BY tc.academic_year DESC,tc.term,cs.weekday,cs.start_period,tc.teaching_class_no"
                        + " LIMIT :lim OFFSET :off")
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*) FROM class_schedules cs"
                + " JOIN teaching_classes tc ON tc.teaching_class_id=cs.teaching_class_id"
                + " JOIN courses c ON c.course_id=tc.course_id" + where);
        if (academicYear != null && !academicYear.isBlank()) {
            q.setParameter("year", academicYear);
            count.setParameter("year", academicYear);
        }
        if (semester != null) {
            q.setParameter("term", semester);
            count.setParameter("term", semester);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = "%" + keyword.trim() + "%";
            q.setParameter("kw", kw);
            count.setParameter("kw", kw);
        }
        return AdminSupport.paged(mapRows(q.getResultList()), page, size,
                ((Number) count.getSingleResult()).longValue());
    }

    public Map<String, Object> get(long id) {
        List<Map<String, Object>> rows = mapRows(em.createNativeQuery(SELECT + " WHERE cs.class_schedule_id=?1")
                .setParameter(1, id).getResultList());
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "排课记录不存在");
        }
        return AdminSupport.paged(rows, 1, 1, 1);
    }

    @Transactional
    public Map<String, Object> create(long classId, long classroomId, int weekday, int startPeriod, int endPeriod,
                                      Integer startWeek, Integer endWeek, String startTime, String endTime) {
        int firstWeek = startWeek == null ? 1 : startWeek;
        int lastWeek = endWeek == null ? 16 : endWeek;
        LocalTime startsAt = parseTime(startTime, "08:00", "开始时间");
        LocalTime endsAt = parseTime(endTime, "08:45", "结束时间");
        validateRanges(startPeriod, endPeriod, firstWeek, lastWeek, startsAt, endsAt);
        ClassContext teachingClass = requireSchedulableClass(classId);
        requireAvailableClassroom(classroomId, teachingClass.capacity());
        validateConflicts(classId, classroomId, teachingClass, weekday, startPeriod, endPeriod,
                firstWeek, lastWeek, null);
        try {
            em.createNativeQuery("INSERT INTO class_schedules(teaching_class_id,classroom_id,weekday,start_period,end_period,"
                    + "start_week,end_week,start_time,end_time) VALUES(?1,?2,?3,?4,?5,?6,?7,?8,?9)")
                    .setParameter(1, classId).setParameter(2, classroomId).setParameter(3, weekday)
                    .setParameter(4, startPeriod).setParameter(5, endPeriod).setParameter(6, firstWeek)
                    .setParameter(7, lastWeek).setParameter(8, startsAt).setParameter(9, endsAt).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "排课记录已存在");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("classScheduleId", id);
        result.put("teachingClassId", classId);
        result.put("classroomId", classroomId);
        result.put("weekday", weekday);
        result.put("startPeriod", startPeriod);
        result.put("endPeriod", endPeriod);
        result.put("startWeek", firstWeek);
        result.put("endWeek", lastWeek);
        result.put("startTime", startsAt.toString());
        result.put("endTime", endsAt.toString());
        return result;
    }

    @Transactional
    public Map<String, Object> update(long id, Long classId, Long classroomId, Integer weekday,
                                      Integer startPeriod, Integer endPeriod, Integer startWeek, Integer endWeek,
                                      String startTime, String endTime) {
        List<?> rows = em.createNativeQuery("SELECT teaching_class_id,classroom_id,weekday,start_period,end_period,"
                + "start_week,end_week,start_time,end_time FROM class_schedules WHERE class_schedule_id=?1")
                .setParameter(1, id).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "排课记录不存在");
        }
        if (classId == null && classroomId == null && weekday == null && startPeriod == null && endPeriod == null
                && startWeek == null && endWeek == null && startTime == null && endTime == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        Object[] current = (Object[]) rows.get(0);
        long targetClassId = classId == null ? ((Number) current[0]).longValue() : classId;
        long targetClassroomId = classroomId == null ? ((Number) current[1]).longValue() : classroomId;
        int targetWeekday = weekday == null ? ((Number) current[2]).intValue() : weekday;
        int targetStartPeriod = startPeriod == null ? ((Number) current[3]).intValue() : startPeriod;
        int targetEndPeriod = endPeriod == null ? ((Number) current[4]).intValue() : endPeriod;
        int targetStartWeek = startWeek == null ? ((Number) current[5]).intValue() : startWeek;
        int targetEndWeek = endWeek == null ? ((Number) current[6]).intValue() : endWeek;
        LocalTime targetStartTime = startTime == null ? asLocalTime(current[7]) : parseTime(startTime, null, "开始时间");
        LocalTime targetEndTime = endTime == null ? asLocalTime(current[8]) : parseTime(endTime, null, "结束时间");
        validateRanges(targetStartPeriod, targetEndPeriod, targetStartWeek, targetEndWeek,
                targetStartTime, targetEndTime);
        ClassContext teachingClass = requireSchedulableClass(targetClassId);
        requireAvailableClassroom(targetClassroomId, teachingClass.capacity());
        validateConflicts(targetClassId, targetClassroomId, teachingClass, targetWeekday,
                targetStartPeriod, targetEndPeriod, targetStartWeek, targetEndWeek, id);
        try {
            em.createNativeQuery("UPDATE class_schedules SET teaching_class_id=?1,classroom_id=?2,weekday=?3,"
                    + "start_period=?4,end_period=?5,start_week=?6,end_week=?7,start_time=?8,end_time=?9"
                    + " WHERE class_schedule_id=?10")
                    .setParameter(1, targetClassId).setParameter(2, targetClassroomId).setParameter(3, targetWeekday)
                    .setParameter(4, targetStartPeriod).setParameter(5, targetEndPeriod)
                    .setParameter(6, targetStartWeek).setParameter(7, targetEndWeek)
                    .setParameter(8, targetStartTime).setParameter(9, targetEndTime).setParameter(10, id)
                    .executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "排课记录已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        List<?> info = em.createNativeQuery("SELECT cs.teaching_class_id,tc.class_status,(SELECT COUNT(*) FROM class_schedules x WHERE x.teaching_class_id=tc.teaching_class_id) FROM class_schedules cs JOIN teaching_classes tc ON tc.teaching_class_id=cs.teaching_class_id WHERE cs.class_schedule_id=?1")
                .setParameter(1, id).getResultList();
        if (info.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "排课记录不存在");
        }
        Object[] a = (Object[]) info.get(0);
        String classStatus = (String) a[1];
        long total = ((Number) a[2]).longValue();
        if (total <= 1 && !"pending".equals(classStatus) && !"cancelled".equals(classStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先将教学班改为待开课或撤销后再删除最后一条排课");
        }
        int changed = em.createNativeQuery("DELETE FROM class_schedules WHERE class_schedule_id=?1")
                .setParameter(1, id).executeUpdate();
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "排课记录不存在");
        }
        return Map.of("deleted", true, "id", id);
    }

    private List<Map<String, Object>> mapRows(List<?> rows) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("classScheduleId", a[0]);
            m.put("teachingClassId", a[1]);
            m.put("teachingClassNo", a[2]);
            m.put("courseNo", a[3]);
            m.put("courseName", a[4]);
            m.put("academicYear", a[5]);
            m.put("semester", a[6]);
            m.put("classroomId", a[7]);
            m.put("classroomNo", a[8]);
            m.put("building", a[9]);
            m.put("roomCapacity", a[10]);
            m.put("weekday", a[11]);
            m.put("startPeriod", a[12]);
            m.put("endPeriod", a[13]);
            m.put("startWeek", a[14]);
            m.put("endWeek", a[15]);
            m.put("startTime", a[16]);
            m.put("endTime", a[17]);
            m.put("teacherNames", a[18] == null ? "" : a[18]);
            m.put("createdAt", a[19]);
            items.add(m);
        }
        return items;
    }

    private void validateRanges(int startPeriod, int endPeriod, int startWeek, int endWeek,
                                LocalTime startTime, LocalTime endTime) {
        if (endPeriod < startPeriod) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束节次不能小于开始节次");
        }
        if (endWeek < startWeek) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束周次不能小于开始周次");
        }
        if (!endTime.isAfter(startTime)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    private LocalTime parseTime(String value, String defaultValue, String label) {
        String text = value == null || value.isBlank() ? defaultValue : value;
        if (text == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "不能为空");
        }
        try {
            return LocalTime.parse(text);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "格式应为 HH:mm 或 HH:mm:ss");
        }
    }

    private LocalTime asLocalTime(Object value) {
        if (value instanceof java.sql.Time time) return time.toLocalTime();
        if (value instanceof LocalTime time) return time;
        return LocalTime.parse(String.valueOf(value));
    }

    private ClassContext requireSchedulableClass(long classId) {
        List<?> rows = em.createNativeQuery("SELECT tc.academic_year,tc.term,tc.max_students,tc.class_status,c.course_category"
                + " FROM teaching_classes tc JOIN courses c ON c.course_id=tc.course_id"
                + " WHERE tc.teaching_class_id=?1").setParameter(1, classId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教学班不存在");
        }
        Object[] row = (Object[]) rows.get(0);
        if (!SCHEDULABLE_STATUS.contains((String) row[3])) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已结课或已撤销的教学班不能排课");
        }
        if (!AdminSupport.exists(em, "SELECT 1 FROM teaching_assignments WHERE teaching_class_id=?1", classId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先为教学班安排任课教师后再排课");
        }
        return new ClassContext((String) row[0], ((Number) row[1]).intValue(), ((Number) row[2]).intValue(),
                REQUIRED_CATEGORIES.contains((String) row[4]));
    }

    private void requireAvailableClassroom(long classroomId, int requiredCapacity) {
        List<?> rows = em.createNativeQuery("SELECT capacity,classroom_status FROM classrooms WHERE classroom_id=?1")
                .setParameter(1, classroomId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教室不存在");
        }
        Object[] row = (Object[]) rows.get(0);
        if (!"available".equals(row[1])) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "教室已停用，不能排课");
        }
        if (((Number) row[0]).intValue() < requiredCapacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "教室容量小于教学班容量");
        }
    }

    private void validateConflicts(long classId, long classroomId, ClassContext teachingClass, int weekday,
                                   int startPeriod, int endPeriod, int startWeek, int endWeek, Long excludeId) {
        if (conflict(classId, classroomId, teachingClass, weekday, startPeriod, endPeriod, startWeek, endWeek,
                excludeId, "class")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教学班在所选周次和节次已有排课");
        }
        if (conflict(classId, classroomId, teachingClass, weekday, startPeriod, endPeriod, startWeek, endWeek,
                excludeId, "room")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教室在所选周次和节次已被占用");
        }
        if (conflict(classId, classroomId, teachingClass, weekday, startPeriod, endPeriod, startWeek, endWeek,
                excludeId, "teacher")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "任课教师在所选周次和节次已有其他排课");
        }
        if (teachingClass.required() && studentConflict(classId, teachingClass, weekday, startPeriod, endPeriod,
                startWeek, endWeek, excludeId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "必修课学生在所选周次和节次已有其他排课");
        }
    }

    /** 单条 SQL 覆盖教学班、教室、任课教师三类占用，用模式开关控制生效条件，避免动态拼接导致参数缺失。 */
    private boolean conflict(long classId, long classroomId, ClassContext teachingClass, int weekday,
                             int startPeriod, int endPeriod, int startWeek, int endWeek, Long excludeId,
                             String mode) {
        String sql = "SELECT 1 FROM class_schedules cs"
                + " JOIN teaching_classes other_tc ON other_tc.teaching_class_id=cs.teaching_class_id"
                + " LEFT JOIN teaching_assignments other_ta ON other_ta.teaching_class_id=cs.teaching_class_id"
                + " LEFT JOIN teaching_assignments current_ta ON current_ta.employee_id=other_ta.employee_id"
                + " AND current_ta.teaching_class_id=:classId"
                + " WHERE other_tc.academic_year=:year AND other_tc.term=:term AND cs.weekday=:weekday"
                + " AND cs.start_week<=:endWeek AND cs.end_week>=:startWeek"
                + " AND cs.start_period<=:endPeriod AND cs.end_period>=:startPeriod"
                + " AND (:excludeId=0 OR cs.class_schedule_id<>:excludeId)"
                + " AND ( (:modeClass=1 AND cs.teaching_class_id=:classId)"
                + " OR (:modeRoom=1 AND cs.classroom_id=:classroomId)"
                + " OR (:modeTeacher=1 AND current_ta.teaching_assignment_id IS NOT NULL) ) LIMIT 1";
        return !em.createNativeQuery(sql).setParameter("classId", classId).setParameter("classroomId", classroomId)
                .setParameter("year", teachingClass.academicYear()).setParameter("term", teachingClass.semester())
                .setParameter("weekday", weekday).setParameter("startPeriod", startPeriod)
                .setParameter("endPeriod", endPeriod).setParameter("startWeek", startWeek)
                .setParameter("endWeek", endWeek).setParameter("excludeId", excludeId == null ? 0 : excludeId)
                .setParameter("modeClass", "class".equals(mode) ? 1 : 0)
                .setParameter("modeRoom", "room".equals(mode) ? 1 : 0)
                .setParameter("modeTeacher", "teacher".equals(mode) ? 1 : 0)
                .getResultList().isEmpty();
    }

    private boolean studentConflict(long classId, ClassContext teachingClass, int weekday, int startPeriod,
                                    int endPeriod, int startWeek, int endWeek, Long excludeId) {
        String sql = "SELECT 1 FROM enrollments current_e"
                + " JOIN enrollments other_e ON other_e.student_id=current_e.student_id"
                + " AND other_e.teaching_class_id<>:classId"
                + " JOIN teaching_classes other_tc ON other_tc.teaching_class_id=other_e.teaching_class_id"
                + " AND other_tc.academic_year=:year AND other_tc.term=:term"
                + " JOIN class_schedules other_cs ON other_cs.teaching_class_id=other_e.teaching_class_id"
                + " AND other_cs.weekday=:weekday"
                + " AND other_cs.start_week<=:endWeek AND other_cs.end_week>=:startWeek"
                + " AND other_cs.start_period<=:endPeriod AND other_cs.end_period>=:startPeriod"
                + " AND (:excludeId=0 OR other_cs.class_schedule_id<>:excludeId)"
                + " WHERE current_e.teaching_class_id=:classId LIMIT 1";
        return !em.createNativeQuery(sql).setParameter("classId", classId)
                .setParameter("year", teachingClass.academicYear()).setParameter("term", teachingClass.semester())
                .setParameter("weekday", weekday).setParameter("startPeriod", startPeriod)
                .setParameter("endPeriod", endPeriod).setParameter("startWeek", startWeek)
                .setParameter("endWeek", endWeek).setParameter("excludeId", excludeId == null ? 0 : excludeId)
                .getResultList().isEmpty();
    }

    private record ClassContext(String academicYear, int semester, int capacity, boolean required) {}
}
