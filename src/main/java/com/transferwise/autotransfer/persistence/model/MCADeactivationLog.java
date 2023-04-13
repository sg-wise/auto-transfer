package com.transferwise.autotransfer.persistence.model;

import lombok.*;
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
public class MCADeactivationLog {
    @Id
    private Long id;
    @Column
    private Long profileId;
    @CreatedDate
    private LocalDateTime createdAt;
    private String activationStatus;

    public enum activationStatus {
        ACTIVATE,
        DEACTIVATE
    }
}
