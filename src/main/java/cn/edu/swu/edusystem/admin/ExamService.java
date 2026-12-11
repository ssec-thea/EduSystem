package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamService {
    @PersistenceContext private EntityManager em;

    private static final String SELECT = "SELECT e.exam_id,e.exam_no,e.exam_name,e.exam_type,e.teaching_class_id,"
            + "tc.teaching_class_no,c.course_no,c.course_name,tc.academic_year,tc.term,tc.class_status,"
            + "(SELECT COUNT(*) FROM exam_schedules es WHERE es.exam_id=e.exam_id),"
            + "(SELECT COUNT(*) FROM exam_candidates ec WHERE ec.exam_id=e.exam_id),"
            + "DATE_FORMAT(e.created_at,'%Y-%m-%d %H:%i:%s')"
            + " FROM exams e JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
            + " JOIN courses c ON c.course_id=tc.course_id";

    public Map<String, Object> list(int page, int size, String academicYear, Integer semester) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term");
        var q = em.createNativeQuery(SELECT + where
                        + " ORDER BY tc.academic_year DESC,tc.term,e.exam_no LIMIT :lim OFFSET :off")
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*) FROM exams e"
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
    public Map<String, Object> create(long teachingClassId, String name, String examType) {
        requireTeachingClass(teachingClassId);
        try {
            em.createNativeQuery("INSERT INTO exams(exam_no,exam_name,exam_type,teaching_class_id)"
                            + " SELECT CONCAT('EX',LPAD(COALESCE(MAX(exam_id),0)+1,10,'0')),?1,?2,?3 FROM exams")
                    .setParameter(1, name).setParameter(2, examType).setParameter(3, teachingClassId)
                    .executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该教学班已存在相同类型的考试");
        }
        long id = AdminSupport.lastId(em);
        Object examNo = em.createNativeQuery("SELECT exam_no FROM exams WHERE exam_id=?1")
                .setParameter(1, id).getSingleResult();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examId", id);
        result.put("examNo", examNo);
        result.put("teachingClassId", teachingClassId);
        result.put("name", name);
        result.put("examType", examType);
        return result;
    }

    @Transactional
    public Map<String, Object> update(long examId, Long teachingClassId, String name, String examType) {
        List<?> rows = em.createNativeQuery("SELECT teaching_class_id,exam_name,exam_type FROM exams"
                + " WHERE exam_id=?1").setParameter(1, examId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试不存在");
        }
        if (teachingClassId == null && name == null && examType == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        Object[] current = (Object[]) rows.get(0);
        long targetClassId = teachingClassId == null ? ((Number) current[0]).longValue() : teachingClassId;
        String targetName = name == null ? (String) current[1] : name;
        String targetType = examType == null ? (String) current[2] : examType;
        requireTeachingClass(targetClassId);
        try {
            em.createNativeQuery("UPDATE exams SET teaching_class_id=?1,exam_name=?2,exam_type=?3 WHERE exam_id=?4")
                    .setParameter(1, targetClassId).setParameter(2, targetName)
                    .setParameter(3, targetType).setParameter(4, examId).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该教学班已存在相同类型的考试");
        }
        return Map.of("id", examId, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long examId) {
        if (AdminSupport.exists(em, "SELECT 1 FROM exams WHERE exam_id=?1", examId) == false) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试不存在");
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM exam_schedules WHERE exam_id=?1", examId)
                || AdminSupport.exists(em, "SELECT 1 FROM exam_candidates WHERE exam_id=?1", examId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该考试已有考试安排或考生记录，无法删除");
        }
        em.createNativeQuery("DELETE FROM exams WHERE exam_id=?1").setParameter(1, examId).executeUpdate();
        return Map.of("deleted", true, "id", examId);
    }

    public Map<String, Object> candidates(long examId, int page, int size, String academicYear, Integer semester) {
        AdminSupport.validatePage(page, size);
        requireExam(examId);
        String base = " FROM exam_candidates ec"
                + " JOIN enrollments en ON en.enrollment_id=ec.enrollment_id"
                + " JOIN students s ON s.student_id=en.student_id"
                + " JOIN exam_schedules es ON es.exam_schedule_id=ec.exam_schedule_id"
                + " JOIN classrooms r ON r.classroom_id=es.classroom_id"
                + " JOIN exams e ON e.exam_id=ec.exam_id"
                + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
                + " WHERE ec.exam_id=:examId"
                + " AND (:modeYear=0 OR tc.academic_year=:year)"
                + " AND (:modeTerm=0 OR tc.term=:term)";
        String select = "SELECT ec.exam_candidate_id,ec.enrollment_id,ec.exam_schedule_id,s.student_id,s.student_no,"
                + "s.full_name,DATE_FORMAT(es.exam_date,'%Y-%m-%d'),TIME_FORMAT(es.start_time,'%H:%i'),"
                + "TIME_FORMAT(es.end_time,'%H:%i'),r.building,r.classroom_no,ec.seat_no,"
                + "DATE_FORMAT(ec.created_at,'%Y-%m-%d %H:%i:%s')" + base
                + " ORDER BY s.student_no,ec.exam_schedule_id LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("examId", examId)
                .setParameter("modeYear", academicYear == null || academicYear.isBlank() ? 0 : 1)
                .setParameter("year", academicYear == null ? "" : academicYear)
                .setParameter("modeTerm", semester == null ? 0 : 1)
                .setParameter("term", semester == null ? 0 : semester)
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*)" + base).setParameter("examId", examId)
                .setParameter("modeYear", academicYear == null || academicYear.isBlank() ? 0 : 1)
                .setParameter("year", academicYear == null ? "" : academicYear)
                .setParameter("modeTerm", semester == null ? 0 : 1)
                .setParameter("term", semester == null ? 0 : semester);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("examCandidateId", a[0]);
            m.put("enrollmentId", a[1]);
            m.put("examScheduleId", a[2]);
            m.put("studentId", a[3]);
            m.put("studentNo", a[4]);
            m.put("studentName", a[5]);
            m.put("examDate", a[6]);
            m.put("startTime", a[7]);
            m.put("endTime", a[8]);
            m.put("building", a[9]);
            m.put("classroomNo", a[10]);
            m.put("seatNo", a[11]);
            m.put("createdAt", a[12]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) count.getSingleResult()).longValue());
    }

    /** 该考试所属教学班的选课记录，供管理端选择考生（辅助接口，不属于原接口清单）。 */
    public List<Map<String, Object>> enrollments(long examId) {
        long classId = requireExam(examId);
        List<?> rows = em.createNativeQuery("SELECT en.enrollment_id,s.student_id,s.student_no,s.full_name,s.class_name,"
                        + "CASE WHEN ec.exam_candidate_id IS NULL THEN 0 ELSE 1 END"
                        + " FROM enrollments en JOIN students s ON s.student_id=en.student_id"
                        + " LEFT JOIN exam_candidates ec ON ec.enrollment_id=en.enrollment_id AND ec.exam_id=:examId"
                        + " WHERE en.teaching_class_id=:classId ORDER BY s.student_no")
                .setParameter("examId", examId).setParameter("classId", classId).getResultList();
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("enrollmentId", a[0]);
            m.put("studentId", a[1]);
            m.put("studentNo", a[2]);
            m.put("studentName", a[3]);
            m.put("className", a[4]);
            m.put("assigned", ((Number) a[5]).intValue() == 1);
            items.add(m);
        }
        return items;
    }

    @Transactional
    public Map<String, Object> assignCandidates(long examId, List<CandidateAssignment> assignments) {
        long classId = requireExam(examId);
        if (assignments == null || assignments.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考生分配列表不能为空");
        }
        Set<Long> classEnrollments = new HashSet<>();
        for (Object o : em.createNativeQuery("SELECT enrollment_id FROM enrollments WHERE teaching_class_id=?1")
                .setParameter(1, classId).getResultList()) {
            classEnrollments.add(((Number) o).longValue());
        }
        Map<Long, ScheduleCapacity> schedules = new HashMap<>();
        for (Object o : em.createNativeQuery("SELECT es.exam_schedule_id,r.capacity,"
                        + "(SELECT COUNT(*) FROM exam_candidates ec WHERE ec.exam_schedule_id=es.exam_schedule_id)"
                        + " FROM exam_schedules es JOIN classrooms r ON r.classroom_id=es.classroom_id"
                        + " WHERE es.exam_id=?1").setParameter(1, examId).getResultList()) {
            Object[] a = (Object[]) o;
            schedules.put(((Number) a[0]).longValue(),
                    new ScheduleCapacity(((Number) a[1]).intValue(), ((Number) a[2]).intValue()));
        }
        Set<Long> seenEnrollments = new HashSet<>();
        Map<Long, Set<String>> seatsBySchedule = new HashMap<>();
        Map<Long, Integer> addedBySchedule = new HashMap<>();
        List<Map<String, Object>> created = new ArrayList<>();
        for (CandidateAssignment item : assignments) {
            long enrollmentId = item.enrollmentId();
            long scheduleId = item.examScheduleId();
            if (!classEnrollments.contains(enrollmentId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "考生未选修该考试所属教学班");
            }
            ScheduleCapacity capacity = schedules.get(scheduleId);
            if (capacity == null) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "考试安排不属于该考试");
            }
            if (!seenEnrollments.add(enrollmentId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "同一考生在本次分配中重复提交");
            }
            if (AdminSupport.exists(em, "SELECT 1 FROM exam_candidates WHERE enrollment_id=?1 AND exam_id=?2",
                    enrollmentId, examId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "该考生已分配该考试");
            }
            String seatNo = item.seatNo() == null || item.seatNo().isBlank() ? null : item.seatNo().trim();
            if (seatNo != null) {
                Set<String> seats = seatsBySchedule.computeIfAbsent(scheduleId, k -> new HashSet<>());
                if (!seats.add(seatNo)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "座位号在同一考试安排内重复");
                }
                if (AdminSupport.exists(em, "SELECT 1 FROM exam_candidates"
                        + " WHERE exam_schedule_id=?1 AND seat_no=?2", scheduleId, seatNo)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "座位号已被占用");
                }
            }
            int added = addedBySchedule.merge(scheduleId, 1, Integer::sum);
            if (capacity.existing() + added > capacity.capacity()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "考场座位人数超过教室容量");
            }
            created.add(new LinkedHashMap<>(Map.of("enrollmentId", enrollmentId,
                    "examScheduleId", scheduleId, "seatNo", seatNo == null ? "" : seatNo)));
        }
        for (Map<String, Object> item : created) {
            try {
                em.createNativeQuery("INSERT INTO exam_candidates(enrollment_id,exam_id,exam_schedule_id,seat_no)"
                                + " VALUES(?1,?2,?3,?4)")
                        .setParameter(1, item.get("enrollmentId")).setParameter(2, examId)
                        .setParameter(3, item.get("examScheduleId"))
                        .setParameter(4, ((String) item.get("seatNo")).isEmpty() ? null : item.get("seatNo"))
                        .executeUpdate();
            } catch (Exception e) {
                AdminSupport.rethrowDb(e, "考生或座位号与现有记录重复");
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("createdCount", created.size());
        result.put("assignments", created);
        return result;
    }

    private void requireTeachingClass(long teachingClassId) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM teaching_classes WHERE teaching_class_id=?1", teachingClassId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教学班不存在");
        }
    }

    private long requireExam(long examId) {
        List<?> rows = em.createNativeQuery("SELECT teaching_class_id FROM exams WHERE exam_id=?1")
                .setParameter(1, examId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试不存在");
        }
        return ((Number) rows.get(0)).longValue();
    }

    private List<Map<String, Object>> mapRows(List<?> rows) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("examId", a[0]);
            m.put("examNo", a[1]);
            m.put("name", a[2]);
            m.put("examType", a[3]);
            m.put("teachingClassId", a[4]);
            m.put("teachingClassNo", a[5]);
            m.put("courseNo", a[6]);
            m.put("courseName", a[7]);
            m.put("academicYear", a[8]);
            m.put("semester", a[9]);
            m.put("classStatus", a[10]);
            m.put("scheduleCount", a[11]);
            m.put("candidateCount", a[12]);
            m.put("createdAt", a[13]);
            items.add(m);
        }
        return items;
    }

    public record CandidateAssignment(Long enrollmentId, Long examScheduleId, String seatNo) {}

    private record ScheduleCapacity(int capacity, int existing) {}
}
