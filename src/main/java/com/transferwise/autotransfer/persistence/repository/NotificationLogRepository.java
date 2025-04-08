package com.transferwise.autotransfer.persistence.repository;

import com.transferwise.autotransfer.persistence.model.NotificationLog;
import org.springframework.data.repository.CrudRepository;

import java.util.Optional;

public interface NotificationLogRepository extends CrudRepository<NotificationLog, Long> {
    Optional<NotificationLog> findFirstByProfileIdAndNotificationIdOrderByNotifiedAtDesc(Long profileId, String notificationId);
}
