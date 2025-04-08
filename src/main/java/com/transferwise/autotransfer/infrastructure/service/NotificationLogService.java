package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.persistence.model.NotificationLog;
import com.transferwise.autotransfer.persistence.repository.NotificationLogRepository;
import com.transferwise.profile.interfaces.Profile;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@AllArgsConstructor
public class NotificationLogService {
    private final NotificationLogRepository repository;

    public NotificationLog log(Profile profile, String notificationId) {
        NotificationLog log = NotificationLog.builder()
            .userId(profile.getUserId())
            .profileId(profile.getId())
            .notificationId(notificationId)
            .build();

        return repository.save(log);
    }

    public Optional<NotificationLog> getLatestLog(Long profileId, String notificationId) {
        return repository.findFirstByProfileIdAndNotificationIdOrderByNotifiedAtDesc(profileId, notificationId);
    }
}
