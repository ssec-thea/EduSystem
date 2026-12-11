package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import java.sql.SQLException;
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
