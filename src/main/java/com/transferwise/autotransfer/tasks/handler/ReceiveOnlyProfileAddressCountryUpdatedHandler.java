package com.transferwise.autotransfer.tasks.handler;

import com.transferwise.autotransfer.receiveonly.ReceiveOnlyComplianceCheckTrigger;
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyComplianceCheckService;
import com.transferwise.profile.interfaces.ProfileUpdatedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@RequiredArgsConstructor
@Service
public class ReceiveOnlyProfileAddressCountryUpdatedHandler {

	private final ReceiveOnlyComplianceCheckService receiveOnlyComplianceCheckService;

	@Transactional(rollbackFor = {Exception.class})
	public void handle(ProfileUpdatedEvent event, Long processingRetryCount) {
		receiveOnlyComplianceCheckService.runComplianceCheck(event.getAggregateId(), ReceiveOnlyComplianceCheckTrigger.ADDRESS_COUNTRY_UPDATE.name(), processingRetryCount);
	}
}
