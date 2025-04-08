package com.transferwise.autotransfer.persistence.model;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;

import java.time.LocalDateTime;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Data
@EqualsAndHashCode
public class NotificationLog {
    @Id
    private Long id;
    @Column
    @NotNull
    private Long userId;
    @Column
    private Long profileId;
    @Column
    @NotNull
    private String notificationId;
    @CreatedDate
    private LocalDateTime notifiedAt;
}
