package com.transferwise.autotransfer.client.usersecurity;

import com.transferwise.security.v1.cmd.CreateDeactivationCommand;
import com.transferwise.security.v1.model.DeactivationReason;
import com.transferwise.security.v1.response.DeactivationValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class RestUserSecurityClient implements UserSecurityClient {
	private static final String DEACTIVATION_REASONS_ENDPOINT = "/v1/users/{userId}/deactivations";

	private final RestTemplate userSecurityRestTemplate;

	public DeactivationValue addDeactivation(Long userId, DeactivationReason reason) {
		log.info("Deactivating user {}", userId);
		try {
			CreateDeactivationCommand command = new CreateDeactivationCommand(reason.toString());

			HttpHeaders headers = new HttpHeaders();
			headers.set("actor", "auto-transfer-service@wise.com");

			HttpEntity<CreateDeactivationCommand> entity = new HttpEntity<>(command, headers);
			ResponseEntity<DeactivationValue> response = userSecurityRestTemplate.exchange(
					DEACTIVATION_REASONS_ENDPOINT,
					HttpMethod.POST,
					entity,
					DeactivationValue.class,
					userId
			);
			return response.getBody();
		} catch (Exception e) {
			log.info("Deactivation of user {} failed with exception {}", userId, e.getMessage());
			throw new UserSecurityClientException(e);
		}
	}
}
