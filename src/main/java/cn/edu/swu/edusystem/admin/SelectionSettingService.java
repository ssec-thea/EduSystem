package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SelectionSettingService {
    @PersistenceContext private EntityManager em;
    private static final Set<String> STATUS = Set.of("enabled", "disabled");
    private static final Pattern YEAR = Pattern.compile("\\d{4}-\\d{4}");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public Map<String, Object> list(int page, int size) {
        AdminSupport.validatePage(page, size);
        String from = " FROM selection_settings";
        String select = "SELECT selection_setting_id,academic_year,term,setting_status,"
                + "DATE_FORMAT(registration_start,'%Y-%m-%dT%H:%i:%s'),DATE_FORMAT(registration_end,'%Y-%m-%dT%H:%i:%s'),"
                + "DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s'),"
                + "CASE WHEN setting_status='enabled' AND NOW()<registration_start THEN 'not_started'"
                + " WHEN setting_status='enabled' AND NOW()>registration_end THEN 'ended'"
                + " WHEN setting_status='enabled' THEN 'ongoing' ELSE 'disabled' END" + from
                + " ORDER BY academic_year DESC,term DESC LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        long total = AdminSupport.count(em, "SELECT COUNT(*)" + from);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("selectionSettingId", a[0]);
            m.put("academicYear", a[1]);
            m.put("semester", a[2]);
            m.put("status", a[3]);
            m.put("startAt", a[4] == null ? null : a[4] + "+08:00");
            m.put("endAt", a[5] == null ? null : a[5] + "+08:00");
            m.put("createdAt", a[6]);
            m.put("effectiveStatus", a[7]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, total);
    }

    @Transactional
    public Map<String, Object> create(String academicYear, Integer semester, String startAt, String endAt, String status) {
        validateYear(academicYear);
        validateSemester(semester);
        validateStatus(status);
        LocalDateTime start = parseIso(startAt);
        LocalDateTime end = parseIso(endAt);
        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
        if ("enabled".equals(status)) {
            requireInWindow(start, end);
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM selection_settings WHERE academic_year=?1 AND term=?2", academicYear, semester)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该学年学期的选课设置已存在");
        }
        try {
            em.createNativeQuery("INSERT INTO selection_settings(academic_year,term,registration_start,registration_end,setting_status)"
                    + " VALUES(?1,?2,?3,?4,?5)")
                    .setParameter(1, academicYear).setParameter(2, semester).setParameter(3, start)
                    .setParameter(4, end).setParameter(5, status).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该学年学期的选课设置已存在");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("selectionSettingId", id);
        r.put("academicYear", academicYear);
        r.put("semester", semester);
        r.put("status", status);
        return r;
    }

    @Transactional
    public Map<String, Object> update(long id, String academicYear, Integer semester, String startAt, String endAt, String status) {
        List<?> row = em.createNativeQuery("SELECT academic_year,term,registration_start,registration_end,setting_status FROM selection_settings WHERE selection_setting_id=?1")
                .setParameter(1, id).getResultList();
        if (row.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "选课设置不存在");
        }
        Object[] cur = (Object[]) row.get(0);
        String year = academicYear != null && !academicYear.isBlank() ? academicYear : (String) cur[0];
        Integer term = semester != null ? semester : ((Number) cur[1]).intValue();
        LocalDateTime start = startAt != null && !startAt.isBlank() ? parseIso(startAt) : asLdt(cur[2]);
        LocalDateTime end = endAt != null && !endAt.isBlank() ? parseIso(endAt) : asLdt(cur[3]);
        String finalStatus = status != null && !status.isBlank() ? status : (String) cur[4];
        if (academicYear != null && !academicYear.isBlank()) validateYear(academicYear);
        if (semester != null) validateSemester(semester);
        if (status != null && !status.isBlank()) validateStatus(status);
        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
        if ("enabled".equals(finalStatus)) {
            requireInWindow(start, end);
        }
        if (AdminSupport.exists(em, "SELECT 1 FROM selection_settings WHERE academic_year=?1 AND term=?2 AND selection_setting_id<>?3", year, term, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该学年学期的选课设置已存在");
        }
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (academicYear != null && !academicYear.isBlank()) { sets.add("academic_year=?"); params.add(academicYear); }
        if (semester != null) { sets.add("term=?"); params.add(semester); }
        if (startAt != null && !startAt.isBlank()) { sets.add("registration_start=?"); params.add(start); }
        if (endAt != null && !endAt.isBlank()) { sets.add("registration_end=?"); params.add(end); }
        if (status != null && !status.isBlank()) { sets.add("setting_status=?"); params.add(status); }
        if (sets.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        params.add(id);
        try {
            var q = em.createNativeQuery("UPDATE selection_settings SET " + String.join(",", sets) + " WHERE selection_setting_id=?");
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "该学年学期的选课设置已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    private void validateYear(String year) {
        if (year == null || !YEAR.matcher(year).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学年格式应为 YYYY-YYYY");
        }
    }

    private void validateSemester(Integer semester) {
        if (semester == null || (semester != 1 && semester != 2)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "学期必须为 1 或 2");
        }
    }

    private void validateStatus(String status) {
        if (status == null || !STATUS.contains(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "状态必须为 enabled 或 disabled");
        }
    }

    private void requireInWindow(LocalDateTime start, LocalDateTime end) {
        LocalDateTime now = LocalDateTime.now(ZONE);
        if (now.isBefore(start) || now.isAfter(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "当前时间不在所选选课时间段内，无法设为开启，请调整时间或先设为关闭");
        }
    }

    private static LocalDateTime asLdt(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDateTime l) return l;
        if (o instanceof java.sql.Timestamp t) return t.toLocalDateTime();
        if (o instanceof java.util.Date d) return d.toInstant().atZone(ZONE).toLocalDateTime();
        return LocalDateTime.parse(String.valueOf(o), FMT);
    }

    private LocalDateTime parseIso(String s) {
        if (s == null || s.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "时间不能为空");
        }
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZONE).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "时间格式应为 ISO 8601，例如 2026-12-10T08:00:00+08:00");
        }
    }
}
