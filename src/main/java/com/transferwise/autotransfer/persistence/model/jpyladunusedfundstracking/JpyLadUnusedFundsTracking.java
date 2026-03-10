package com.transferwise.autotransfer.persistence.model.jpyladunusedfundstracking;

import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Getter
@Builder(toBuilder = true)
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Table("jpy_lad_unused_funds_tracking")
public class JpyLadUnusedFundsTracking {

    @Id
    private Long id;

    @Column
    @NonNull
    private Long profileId;

    @Column
    @NonNull
    private JpyLadUnusedFundsTrackingState state;

    @CreatedDate
    @Column
    private Instant startedAt;

    @LastModifiedDate
    @Column
    private Instant updatedAt;

    @Column
    private Instant closedAt;
}
