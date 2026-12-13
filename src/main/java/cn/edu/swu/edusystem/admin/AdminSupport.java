package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Shared helpers for admin controllers/services: paging, validation, DB error mapping. */
final class AdminSupport {
    private AdminSupport() {}

    static void validatePage(int page, int size) {
        if (page < 1 || size < 1 || size > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分页参数无效");
        }
    }

    static Map<String, Object> paged(List<?> rows, int page, int size, long total) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("items", rows);
        m.put("page", page);
        m.put("pageSize", size);
        m.put("total", total);
        return m;
    }

    static long count(EntityManager em, String sql) {
        return ((Number) em.createNativeQuery(sql).getSingleResult()).longValue();
    }

    static long lastId(EntityManager em) {
        return ((Number) em.createNativeQuery("SELECT LAST_INSERT_ID()").getSingleResult()).longValue();
    }

    static boolean exists(EntityManager em, String sql, Object... params) {
        var q = em.createNativeQuery(sql);
        for (int i = 0; i < params.length; i++) {
            q.setParameter(i + 1, params[i]);
        }
        return !q.getResultList().isEmpty();
    }

    static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试日期不能为空");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "考试日期格式应为 YYYY-MM-DD");
        }
    }

    static LocalTime parseTime(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "不能为空");
        }
        try {
            return LocalTime.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "格式应为 HH:mm 或 HH:mm:ss");
        }
    }

    static void validateTimeRange(LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "结束时间必须晚于开始时间");
        }
    }

    static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof LocalDate date) return date;
        return LocalDate.parse(String.valueOf(value));
    }

    static LocalTime toLocalTime(Object value) {
        if (value instanceof java.sql.Time time) return time.toLocalTime();
        if (value instanceof LocalTime time) return time;
        return LocalTime.parse(String.valueOf(value));
    }

    /** Map a native-SQL exception to a business error: unique -> 409, FK/range/null -> 400. */
    static void rethrowDb(Exception e, String dupMessage) {
        SQLException s = rootSql(e);
        if (s != null) {
            int code = s.getErrorCode();
            if (code == 1062) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, dupMessage);
            }
            if (code == 1452 || code == 1451 || code == 1048 || code == 1264 || code == 1265) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "参数值无效或关联数据不存在");
            }
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "数据冲突或参数无效");
    }

    private static SQLException rootSql(Throwable t) {
        while (t != null) {
            if (t instanceof SQLException s) {
                return s;
            }
            t = t.getCause();
        }
        return null;
    }
}
