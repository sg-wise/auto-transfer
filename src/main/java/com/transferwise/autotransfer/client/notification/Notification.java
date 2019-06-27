package com.transferwise.autotransfer.client.notification;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class Notification implements Serializable {
	private String notificationId;
	private Long transferId;
	private Long profileId;
}
