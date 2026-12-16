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
public class ClassroomService {
    @PersistenceContext private EntityManager em;
    private static final Set<String> STATUS = Set.of("available", "inactive");

    public Map<String, Object> list(int page, int size, String building, String keyword) {
        AdminSupport.validatePage(page, size);
        boolean byName = keyword != null && !keyword.isBlank();
        String where = " WHERE 1=1" + (building == null || building.isBlank() ? "" : " AND building=:b")
                + (byName ? " AND (building LIKE :kw OR classroom_no LIKE :kw)" : "");
        String from = " FROM classrooms" + where;
        String select = "SELECT classroom_id,classroom_no,building,capacity,classroom_status,"
                + "DATE_FORMAT(created_at,'%Y-%m-%d %H:%i:%s')" + from
                + " ORDER BY building,classroom_no LIMIT :lim OFFSET :off";
        var q = em.createNativeQuery(select).setParameter("lim", size).setParameter("off", (page - 1) * size);
        var cq = em.createNativeQuery("SELECT COUNT(*)" + from);
        if (building != null && !building.isBlank()) {
            q.setParameter("b", building.trim());
            cq.setParameter("b", building.trim());
        }
        if (byName) {
            String kw = "%" + keyword.trim() + "%";
            q.setParameter("kw", kw);
            cq.setParameter("kw", kw);
        }
        List<Map<String, Object>> items = new ArrayList<>();
        for (Object o : q.getResultList()) {
            Object[] a = (Object[]) o;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("classroomId", a[0]);
            m.put("classroomNo", a[1]);
            m.put("building", a[2]);
            m.put("capacity", a[3]);
            m.put("classroomStatus", a[4]);
            m.put("createdAt", a[5]);
            items.add(m);
        }
        return AdminSupport.paged(items, page, size, ((Number) cq.getSingleResult()).longValue());
    }

    @Transactional
    public Map<String, Object> create(String classroomNo, String building, Integer capacity) {
        validateCapacity(capacity);
        try {
            em.createNativeQuery("INSERT INTO classrooms(classroom_no,building,capacity) VALUES(?1,?2,?3)")
                    .setParameter(1, classroomNo).setParameter(2, building).setParameter(3, capacity).executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "教室编号已存在");
        }
        long id = AdminSupport.lastId(em);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("classroomId", id);
        r.put("classroomNo", classroomNo);
        r.put("building", building);
        r.put("capacity", capacity);
        return r;
    }

    @Transactional
    public Map<String, Object> update(long id, String classroomNo, String building, Integer capacity, String classroomStatus) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM classrooms WHERE classroom_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教室不存在");
        }
        if (classroomStatus != null && !classroomStatus.isBlank() && !STATUS.contains(classroomStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "教室状态无效");
        }
        if ("inactive".equals(classroomStatus) && isInUse(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "教室仍被排课或考试安排使用，无法停用");
        }
        if (capacity != null) {
            validateCapacity(capacity);
            if (isInUse(id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "教室已被排课或考试安排使用，无法修改容量");
            }
        }
        List<String> sets = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (classroomNo != null && !classroomNo.isBlank()) { sets.add("classroom_no=?"); params.add(classroomNo); }
        if (building != null && !building.isBlank()) { sets.add("building=?"); params.add(building); }
        if (capacity != null) { sets.add("capacity=?"); params.add(capacity); }
        if (classroomStatus != null && !classroomStatus.isBlank()) { sets.add("classroom_status=?"); params.add(classroomStatus); }
        if (sets.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "没有可更新的字段");
        }
        params.add(id);
        try {
            var q = em.createNativeQuery("UPDATE classrooms SET " + String.join(",", sets) + " WHERE classroom_id=?");
            for (int i = 0; i < params.size(); i++) q.setParameter(i + 1, params.get(i));
            q.executeUpdate();
        } catch (Exception e) {
            AdminSupport.rethrowDb(e, "教室编号已存在");
        }
        return Map.of("id", id, "updated", true);
    }

    @Transactional
    public Map<String, Object> delete(long id) {
        if (!AdminSupport.exists(em, "SELECT 1 FROM classrooms WHERE classroom_id=?1", id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "教室不存在");
        }
        if (isInUse(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "教室仍被排课或考试安排使用，无法停用");
        }
        em.createNativeQuery("UPDATE classrooms SET classroom_status='inactive' WHERE classroom_id=?1").setParameter(1, id).executeUpdate();
        return Map.of("deleted", true, "id", id);
    }

    private boolean isInUse(long id) {
        return AdminSupport.exists(em, "SELECT 1 FROM class_schedules WHERE classroom_id=?1", id)
                || AdminSupport.exists(em, "SELECT 1 FROM exam_schedules WHERE classroom_id=?1", id);
    }

    private void validateCapacity(Integer capacity) {
        if (capacity == null || capacity <= 0 || capacity > 65535) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "容量必须大于 0");
        }
    }
}
