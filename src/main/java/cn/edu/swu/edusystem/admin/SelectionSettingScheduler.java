package cn.edu.swu.edusystem.admin;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 选课时间窗口到期后自动将设置置为 disabled。 */
@Component
public class SelectionSettingScheduler {
    @PersistenceContext private EntityManager em;

    @Scheduled(fixedDelay = 60000, initialDelay = 15000)
    @Transactional
    public void disableExpiredSettings() {
        em.createNativeQuery("UPDATE selection_settings SET setting_status='disabled'"
                + " WHERE setting_status='enabled' AND NOW() > registration_end").executeUpdate();
    }
}
