package com.transferwise.autotransfer.model.notification;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateMessageCommand {

	private String id;

	private String notificationId;

	private Long userId;

	private Long profileId;

	private Object payload;
}
