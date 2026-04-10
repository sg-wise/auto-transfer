package com.transferwise.autotransfer.persistence.model;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;

@Getter
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class AlipayPlusPartialRefund {
    @Id
    private Long id;

    private String refundRequestId;

    private long refundTransferId;

    @CreatedDate
    private LocalDateTime createdAt;
}
