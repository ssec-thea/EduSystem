package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ExamService {
    @PersistenceContext private EntityManager em;

    private static final Map<String, String> TYPE_LABEL = Map.of(
            "final", "期末考试",
            "midterm", "期中考试",
            "makeup", "补考",
            "other", "其他考试");

    private static final String SELECT = "SELECT e.exam_id,e.exam_no,e.exam_name,e.exam_type,e.teaching_class_id,"
            + "tc.teaching_class_no,c.course_id,c.course_no,c.course_name,tc.academic_year,tc.term,tc.class_status,"
            + "(SELECT COUNT(*) FROM exam_schedules es WHERE es.exam_id=e.exam_id),"
            + "(SELECT COUNT(*) FROM exam_candidates ec WHERE ec.exam_id=e.exam_id),"
            + "(SELECT MIN(es.exam_schedule_id) FROM exam_schedules es WHERE es.exam_id=e.exam_id),"
            + "(SELECT MIN(es.classroom_id) FROM exam_schedules es WHERE es.exam_id=e.exam_id),"
            + "(SELECT MIN(CONCAT(r.building,' ',r.classroom_no)) FROM exam_schedules es"
            + " JOIN classrooms r ON r.classroom_id=es.classroom_id WHERE es.exam_id=e.exam_id),"
            + "(SELECT MIN(r.capacity) FROM exam_schedules es"
            + " JOIN classrooms r ON r.classroom_id=es.classroom_id WHERE es.exam_id=e.exam_id),"
            + "(SELECT COUNT(*) FROM invigilators i JOIN exam_schedules es"
            + " ON es.exam_schedule_id=i.exam_schedule_id WHERE es.exam_id=e.exam_id),"
            + "(SELECT COUNT(*) FROM enrollments en WHERE en.teaching_class_id=e.teaching_class_id),"
            + "DATE_FORMAT(s.exam_date,'%Y-%m-%d'),TIME_FORMAT(s.start_time,'%H:%i'),"
            + "TIME_FORMAT(s.end_time,'%H:%i'),"
            + "DATE_FORMAT(e.created_at,'%Y-%m-%d %H:%i:%s')"
            + " FROM exams e JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
            + " JOIN courses c ON c.course_id=tc.course_id"
            + " LEFT JOIN course_exam_sessions s ON s.course_id=tc.course_id"
            + " AND s.academic_year=tc.academic_year AND s.term=tc.term AND s.exam_type=e.exam_type";

    public Map<String, Object> list(int page, int size, String academicYear, Integer semester, Long courseId, String keyword) {
        AdminSupport.validatePage(page, size);
        String where = " WHERE 1=1"
                + (academicYear == null || academicYear.isBlank() ? "" : " AND tc.academic_year=:year")
                + (semester == null ? "" : " AND tc.term=:term")
                + (courseId == null ? "" : " AND tc.course_id=:courseId")
                + (keyword == null || keyword.isBlank() ? "" : " AND (e.exam_name LIKE :kw OR c.course_name LIKE :kw)");
        var q = em.createNativeQuery(SELECT + where
                        + " ORDER BY tc.academic_year DESC,tc.term,c.course_no,e.exam_type,tc.teaching_class_no"
                        + " LIMIT :lim OFFSET :off")
                .setParameter("lim", size).setParameter("off", (page - 1) * size);
        var count = em.createNativeQuery("SELECT COUNT(*) FROM exams e"
                + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
                + " JOIN courses c ON c.course_id=tc.course_id" + where);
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
        return AdminSupport.paged(mapRows(q.getResultList()), page, size,
                ((Number) count.getSingleResult()).longValue());
    }

    /**
     * 创建课程级考试场次：为该课程该学期全部有效教学班各建一条考试记录，
     * 所有教学班共用同一考试时间；任一教学班没有选课学生时整单拒绝。
     */
    @Transactional
    public Map<String, Object> createSession(long courseId, String academicYear, int semester, String examType,
                                             String examDate, String startTime, String endTime) {
        LocalDate date = AdminSupport.parseDate(examDate);
        LocalTime startsAt = AdminSupport.parseTime(startTime, "开始时间");
        LocalTime endsAt = AdminSupport.parseTime(endTime, "结束时间");
        AdminSupport.validateTimeRange(startsAt, endsAt);

        List<?> courses = em.createNativeQuery("SELECT course_name FROM courses WHERE course_id=?1")
                .setParameter(1, courseId).getResultList();
        if (courses.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "课程不存在");
        }
        String courseName = (String) courses.get(0);

        List<?> classes = em.createNativeQuery("SELECT tc.teaching_class_id,tc.teaching_class_no,"
                        + "(SELECT COUNT(*) FROM enrollments en WHERE en.teaching_class_id=tc.teaching_class_id)"
                        + " FROM teaching_classes tc WHERE tc.course_id=?1 AND tc.academic_year=?2"
                        + " AND tc.term=?3 AND tc.class_status<>'cancelled' ORDER BY tc.teaching_class_no")
                .setParameter(1, courseId).setParameter(2, academicYear).setParameter(3, semester)
                .getResultList();
        if (classes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该课程所选学期没有可安排考试的教学班");
        }
        List<String> emptyClasses = new ArrayList<>();
        for (Object o : classes) {
            Object[] a = (Object[]) o;
            if (((Number) a[2]).longValue() == 0) {
                emptyClasses.add((String) a[1]);
            }
        }
        if (!emptyClasses.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "以下教学班没有选课学生，无法安排考试：" + String.join("、", emptyClasses));
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM course_exam_sessions"
                + " WHERE course_id=?1 AND academic_year=?2 AND term=?3 AND exam_type=?4",
                courseId, academicYear, semester, examType)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该课程本学期已存在相同类型的考试场次");
        }

        try {
            em.createNativeQuery("INSERT INTO course_exam_sessions"
                            + "(course_id,academic_year,term,exam_type,exam_date,start_time,end_time)"
                            + " VALUES(?1,?2,?3,?4,?5,?6,?7)")
                    .setParameter(1, courseId).setParameter(2, academicYear).setParameter(3, semester)
                    .setParameter(4, examType).setParameter(5, date).setParameter(6, startsAt)
                    .setParameter(7, endsAt).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该课程本学期已存在相同类型的考试场次");
        }
        long sessionId = AdminSupport.lastId(em);

        String label = TYPE_LABEL.getOrDefault(examType, examType);
        String examName = courseName + label;
        if (examName.length() > 100) {
            examName = examName.substring(0, 100);
        }
        List<Map<String, Object>> created = new ArrayList<>();
        for (Object o : classes) {
            Object[] a = (Object[]) o;
            long teachingClassId = ((Number) a[0]).longValue();
            long seq = ((Number) em.createNativeQuery("SELECT COALESCE(MAX(exam_id),0)+1 FROM exams")
                    .getSingleResult()).longValue();
            String examNo = "EX" + String.format("%010d", seq);
            try {
                em.createNativeQuery("INSERT INTO exams(exam_no,exam_name,exam_type,teaching_class_id)"
                                + " VALUES(?1,?2,?3,?4)")
                        .setParameter(1, examNo).setParameter(2, examName).setParameter(3, examType)
                        .setParameter(4, teachingClassId).executeUpdate();
            } catch (Exception e) {
                AdminSupport.rethrowDb(e, "该教学班已存在相同类型的考试");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("examId", AdminSupport.lastId(em));
            item.put("examNo", examNo);
            item.put("teachingClassId", teachingClassId);
            item.put("teachingClassNo", a[1]);
            created.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examSessionId", sessionId);
        result.put("courseId", courseId);
        result.put("academicYear", academicYear);
        result.put("semester", semester);
        result.put("examType", examType);
        result.put("examDate", date.toString());
        result.put("startTime", startsAt.toString());
        result.put("endTime", endsAt.toString());
        result.put("exams", created);
        return result;
    }

    /**
     * 修改考试：可改名称；提供时间时整组联动更新场次与同组所有考试安排，
     * 并逐场校验教室与监考冲突。
     */
    @Transactional
    public Map<String, Object> update(long examId, String name, String examDate, String startTime, String endTime) {
        Object[] group = requireGroup(examId);
        long courseId = ((Number) group[0]).longValue();
        String academicYear = (String) group[1];
        int term = ((Number) group[2]).intValue();
        String examType = (String) group[3];

        boolean hasTime = examDate != null || startTime != null || endTime != null;
        if (name == null && !hasTime) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        if (name != null && name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试名称不能为空");
        }
        if (name != null) {
            em.createNativeQuery("UPDATE exams SET exam_name=?1 WHERE exam_id=?2")
                    .setParameter(1, name).setParameter(2, examId).executeUpdate();
        }
        if (hasTime) {
            if (examDate == null || startTime == null || endTime == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试日期、开始时间和结束时间必须同时提供");
            }
            LocalDate date = AdminSupport.parseDate(examDate);
            LocalTime startsAt = AdminSupport.parseTime(startTime, "开始时间");
            LocalTime endsAt = AdminSupport.parseTime(endTime, "结束时间");
            AdminSupport.validateTimeRange(startsAt, endsAt);

            List<Long> examIds = groupExamIds(courseId, academicYear, term, examType);
            List<?> schedules = em.createNativeQuery("SELECT es.exam_schedule_id,es.classroom_id"
                            + " FROM exam_schedules es WHERE es.exam_id IN ("
                            + joinIds(examIds) + ")")
                    .getResultList();
            Set<Long> rooms = new HashSet<>();
            for (Object o : schedules) {
                Object[] a = (Object[]) o;
                if (!rooms.add(((Number) a[1]).longValue())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "同一场次内多个教学班不能使用同一考场");
                }
            }
            for (Object o : schedules) {
                Object[] a = (Object[]) o;
                validateRoomConflict(((Number) a[1]).longValue(), date, startsAt, endsAt, examIds, null);
            }
            validateInvigilatorConflicts(examIds, date, startsAt, endsAt);

            int changed = em.createNativeQuery("UPDATE course_exam_sessions SET exam_date=?1,start_time=?2,"
                            + "end_time=?3 WHERE course_id=?4 AND academic_year=?5 AND term=?6 AND exam_type=?7")
                    .setParameter(1, date).setParameter(2, startsAt).setParameter(3, endsAt)
                    .setParameter(4, courseId).setParameter(5, academicYear).setParameter(6, term)
                    .setParameter(7, examType).executeUpdate();
            if (changed == 0) {
                try {
                    em.createNativeQuery("INSERT INTO course_exam_sessions"
                                    + "(course_id,academic_year,term,exam_type,exam_date,start_time,end_time)"
                                    + " VALUES(?1,?2,?3,?4,?5,?6,?7)")
                            .setParameter(1, courseId).setParameter(2, academicYear)
                            .setParameter(3, term).setParameter(4, examType).setParameter(5, date)
                            .setParameter(6, startsAt).setParameter(7, endsAt).executeUpdate();
                } catch (Exception e) {
                    AdminSupport.rethrowDb(e, "考试场次时间更新失败");
                }
            }
            em.createNativeQuery("UPDATE exam_schedules es"
                            + " JOIN exams e ON e.exam_id=es.exam_id"
                            + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
                            + " SET es.exam_date=?1,es.start_time=?2,es.end_time=?3"
                            + " WHERE tc.course_id=?4 AND tc.academic_year=?5 AND tc.term=?6 AND e.exam_type=?7")
                    .setParameter(1, date).setParameter(2, startsAt).setParameter(3, endsAt)
                    .setParameter(4, courseId).setParameter(5, academicYear).setParameter(6, term)
                    .setParameter(7, examType).executeUpdate();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examId", examId);
        result.put("updated", true);
        return result;
    }

    /** 删除考试并级联清理考生、监考与考试安排；同场次无剩余考试时删除场次。 */
    @Transactional
    public Map<String, Object> delete(long examId) {
        Object[] group = requireGroup(examId);
        long courseId = ((Number) group[0]).longValue();
        String academicYear = (String) group[1];
        int term = ((Number) group[2]).intValue();
        String examType = (String) group[3];

        em.createNativeQuery("DELETE FROM exam_candidates WHERE exam_id=?1")
                .setParameter(1, examId).executeUpdate();
        em.createNativeQuery("DELETE FROM invigilators WHERE exam_schedule_id IN"
                        + " (SELECT exam_schedule_id FROM exam_schedules WHERE exam_id=?1)")
                .setParameter(1, examId).executeUpdate();
        em.createNativeQuery("DELETE FROM exam_schedules WHERE exam_id=?1")
                .setParameter(1, examId).executeUpdate();
        em.createNativeQuery("DELETE FROM exams WHERE exam_id=?1")
                .setParameter(1, examId).executeUpdate();

        long remaining = ((Number) em.createNativeQuery("SELECT COUNT(*) FROM exams e"
                        + " JOIN teaching_classes tc ON tc.teaching_class_id=e.teaching_class_id"
                        + " WHERE tc.course_id=?1 AND tc.academic_year=?2 AND tc.term=?3 AND e.exam_type=?4")
                .setParameter(1, courseId).setParameter(2, academicYear).setParameter(3, term)
                .setParameter(4, examType).getSingleResult()).longValue();
        if (remaining == 0) {
            em.createNativeQuery("DELETE FROM course_exam_sessions"
                            + " WHERE course_id=?1 AND academic_year=?2 AND term=?3 AND exam_type=?4")
                    .setParameter(1, courseId).setParameter(2, academicYear).setParameter(3, term)
                    .setParameter(4, examType).executeUpdate();
        }
        return Map.of("deleted", true, "id", examId);
    }

    public Map<String, Object> candidates(long examId, int page, int size, String academicYear, Integer semester) {
        AdminSupport.validatePage(page, size);
        requireGroup(examId);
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
                + " ORDER BY ec.seat_no,s.student_no LIMIT :lim OFFSET :off";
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

    /** 该考试所属教学班的选课记录，供管理端查看考生分配状态（辅助接口，不属于原接口清单）。 */
    public List<Map<String, Object>> enrollments(long examId) {
        Object[] group = requireGroup(examId);
        long classId = ((Number) group[4]).longValue();
        List<?> rows = em.createNativeQuery("SELECT en.enrollment_id,s.student_id,s.student_no,s.full_name,s.class_name,"
                        + "CASE WHEN ec.exam_candidate_id IS NULL THEN 0 ELSE 1 END,ec.seat_no"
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
            m.put("seatNo", a[6]);
            items.add(m);
        }
        return items;
    }

    /**
     * 一键为全部未分配学生分配座位。座位号在教室容量范围内由服务端随机生成，
     * 并剔除已被占用的座位。
     */
    @Transactional
    public Map<String, Object> assignAllCandidates(long examId) {
        Object[] group = requireGroup(examId);
        long classId = ((Number) group[4]).longValue();

        List<?> schedules = em.createNativeQuery("SELECT es.exam_schedule_id,r.capacity"
                        + " FROM exam_schedules es JOIN classrooms r ON r.classroom_id=es.classroom_id"
                        + " WHERE es.exam_id=?1 ORDER BY es.exam_schedule_id")
                .setParameter(1, examId).getResultList();
        if (schedules.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "请先为该考试安排考场");
        }
        if (schedules.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该考试存在多条考试安排，请先调整为一个考场");
        }
        Object[] schedule = (Object[]) schedules.get(0);
        long scheduleId = ((Number) schedule[0]).longValue();
        int capacity = ((Number) schedule[1]).intValue();

        List<?> pendingRows = em.createNativeQuery("SELECT en.enrollment_id FROM enrollments en"
                        + " WHERE en.teaching_class_id=?1 AND NOT EXISTS (SELECT 1 FROM exam_candidates ec"
                        + " WHERE ec.enrollment_id=en.enrollment_id AND ec.exam_id=?2) ORDER BY en.enrollment_id")
                .setParameter(1, classId).setParameter(2, examId).getResultList();
        if (pendingRows.isEmpty()) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("createdCount", 0);
            result.put("assignments", List.of());
            return result;
        }

        Set<String> usedSeats = new HashSet<>();
        for (Object o : em.createNativeQuery("SELECT seat_no FROM exam_candidates"
                        + " WHERE exam_schedule_id=?1 AND seat_no IS NOT NULL")
                .setParameter(1, scheduleId).getResultList()) {
            usedSeats.add(String.valueOf(o));
        }
        long existing = AdminSupport.count(em, "SELECT COUNT(*) FROM exam_candidates"
                + " WHERE exam_schedule_id=" + scheduleId);
        if (existing + pendingRows.size() > capacity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "考场容量不足，无法容纳全部考生");
        }

        List<String> pool = new ArrayList<>();
        for (int i = 1; i <= capacity; i++) {
            String seat = String.format("%02d", i);
            if (!usedSeats.contains(seat)) {
                pool.add(seat);
            }
        }
        for (int i = pool.size() - 1; i > 0; i--) {
            int j = ThreadLocalRandom.current().nextInt(i + 1);
            String tmp = pool.get(i);
            pool.set(i, pool.get(j));
            pool.set(j, tmp);
        }

        List<Map<String, Object>> created = new ArrayList<>();
        for (int i = 0; i < pendingRows.size(); i++) {
            long enrollmentId = ((Number) pendingRows.get(i)).longValue();
            String seatNo = pool.get(i);
            try {
                em.createNativeQuery("INSERT INTO exam_candidates(enrollment_id,exam_id,exam_schedule_id,seat_no)"
                                + " VALUES(?1,?2,?3,?4)")
                        .setParameter(1, enrollmentId).setParameter(2, examId)
                        .setParameter(3, scheduleId).setParameter(4, seatNo).executeUpdate();
            } catch (Exception e) {
                AdminSupport.rethrowDb(e, "考生或座位号与现有记录重复");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("enrollmentId", enrollmentId);
            item.put("examScheduleId", scheduleId);
            item.put("seatNo", seatNo);
            created.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("createdCount", created.size());
        result.put("assignments", created);
        return result;
    }

    @Transactional
    public Map<String, Object> removeCandidate(long examId, long enrollmentId) {
        requireGroup(examId);
        int changed = em.createNativeQuery("DELETE FROM exam_candidates"
                        + " WHERE exam_id=?1 AND enrollment_id=?2")
                .setParameter(1, examId).setParameter(2, enrollmentId).executeUpdate();
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考生分配记录不存在");
        }
        return Map.of("deleted", true, "enrollmentId", enrollmentId);
    }

    /** 返回课程、学年、学期、考试类型、教学班 ID。 */
    private Object[] requireGroup(long examId) {
        List<?> rows = em.createNativeQuery("SELECT tc.course_id,tc.academic_year,tc.term,e.exam_type,"
                        + "e.teaching_class_id FROM exams e JOIN teaching_classes tc"
                        + " ON tc.teaching_class_id=e.teaching_class_id WHERE e.exam_id=?1")
                .setParameter(1, examId).getResultList();
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "考试不存在");
        }
        return (Object[]) rows.get(0);
    }

    private List<Long> groupExamIds(long courseId, String academicYear, int term, String examType) {
        List<Long> ids = new ArrayList<>();
        for (Object o : em.createNativeQuery("SELECT e.exam_id FROM exams e JOIN teaching_classes tc"
                        + " ON tc.teaching_class_id=e.teaching_class_id"
                        + " WHERE tc.course_id=?1 AND tc.academic_year=?2 AND tc.term=?3 AND e.exam_type=?4")
                .setParameter(1, courseId).setParameter(2, academicYear).setParameter(3, term)
                .setParameter(4, examType).getResultList()) {
            ids.add(((Number) o).longValue());
        }
        return ids;
    }

    /** 教室时间冲突：排除同场次内正在整体调整的考试。 */
    private void validateRoomConflict(long classroomId, LocalDate date, LocalTime start, LocalTime end,
                                      List<Long> excludeExamIds, Long excludeScheduleId) {
        String sql = "SELECT 1 FROM exam_schedules es WHERE es.classroom_id=?1 AND es.exam_date=?2"
                + " AND es.start_time<?3 AND es.end_time>?4"
                + (excludeExamIds.isEmpty() ? "" : " AND es.exam_id NOT IN (" + joinIds(excludeExamIds) + ")")
                + (excludeScheduleId == null ? "" : " AND es.exam_schedule_id<>" + excludeScheduleId)
                + " LIMIT 1";
        boolean conflict = !em.createNativeQuery(sql).setParameter(1, classroomId).setParameter(2, date)
                .setParameter(3, end).setParameter(4, start).getResultList().isEmpty();
        if (conflict) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该教室在所选时间段已有考试安排");
        }
    }

    /** 监考冲突：同场次教师的监考安排整体调整后不得与其他监考重叠。 */
    private void validateInvigilatorConflicts(List<Long> examIds, LocalDate date, LocalTime start, LocalTime end) {
        List<?> rows = em.createNativeQuery("SELECT DISTINCT i.employee_id,emp.full_name FROM invigilators i"
                        + " JOIN exam_schedules es ON es.exam_schedule_id=i.exam_schedule_id"
                        + " JOIN employees emp ON emp.employee_id=i.employee_id"
                        + " WHERE es.exam_id IN (" + joinIds(examIds) + ")")
                .getResultList();
        for (Object o : rows) {
            Object[] a = (Object[]) o;
            String sql = "SELECT 1 FROM invigilators i JOIN exam_schedules es"
                    + " ON es.exam_schedule_id=i.exam_schedule_id"
                    + " WHERE i.employee_id=?1 AND es.exam_date=?2 AND es.start_time<?3 AND es.end_time>?4"
                    + " AND es.exam_id NOT IN (" + joinIds(examIds) + ") LIMIT 1";
            boolean conflict = !em.createNativeQuery(sql).setParameter(1, a[0]).setParameter(2, date)
                    .setParameter(3, end).setParameter(4, start).getResultList().isEmpty();
            if (conflict) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "监考教师 " + a[1] + " 在所选时间已有其他监考安排");
            }
        }
    }

    private String joinIds(List<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i).longValue());
        }
        return sb.toString();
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
            m.put("courseId", a[6]);
            m.put("courseNo", a[7]);
            m.put("courseName", a[8]);
            m.put("academicYear", a[9]);
            m.put("semester", a[10]);
            m.put("classStatus", a[11]);
            m.put("scheduleCount", a[12]);
            m.put("candidateCount", a[13]);
            m.put("examScheduleId", a[14]);
            m.put("classroomId", a[15]);
            m.put("roomLabel", a[16]);
            m.put("roomCapacity", a[17]);
            m.put("invigilatorCount", a[18]);
            m.put("enrolledCount", a[19]);
            m.put("examDate", a[20]);
            m.put("startTime", a[21]);
            m.put("endTime", a[22]);
            m.put("createdAt", a[23]);
            items.add(m);
        }
        return items;
    }
}
