package com.transferwise.autotransfer.client;

import com.transferwise.autotransfer.service.messaging.BalanceServiceChannels;
import com.transferwise.balance.api.event.DepositEvent;
import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.IHttpClientBuilder;
import com.transferwise.rest.xrequestid.XRequestIdInterceptor;
import com.transferwise.tasks.helpers.kafka.messagetotask.IKafkaMessageHandler;
import com.transferwise.tasks.helpers.kafka.messagetotask.KafkaMessageToTaskConverter;
import feign.Contract;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.cloud.netflix.ribbon.RibbonClient;
import org.springframework.cloud.netflix.ribbon.RibbonClientConfiguration;
import org.springframework.cloud.netflix.ribbon.RibbonClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsResourceDetails;
import org.springframework.web.client.RestTemplate;
import com.transferwise.rest.httpclient.HttpClientBuilder;

import java.util.Arrays;


@Configuration
@RibbonClients({
		@RibbonClient(name = "balance", configuration = RibbonClientConfiguration.class),
		@RibbonClient(name = "account-details", configuration = RibbonClientConfiguration.class),
		@RibbonClient(name = "payin-service", configuration = RibbonClientConfiguration.class)
})
public class ClientConfiguration
{
	@Value("${transferwise.ads.baseUri:http://account-details}")
	private String adsBaseUri;

	@Value("${transferwise.payin.baseUri:http://payin-service}")
	private String payinBaseUri;

	@Value("${transferwise.security.bouncer.client-id:}")
	private String oAuth2ClientId;

	@Value("${transferwise.security.bouncer.client-secret:}")
	private String oAuth2ClientSecret;

	@Value("${transferwise.security.bouncer.jwt-token-url:}")
	private String oAuth2TokenUrl;

	@Value("${security.oauth2.client.grant-type:client_credentials}")
	private String oAuth2GrantType;

	@Value("${transferwise.http.request.timeout:60000}")
	private Integer httpRequestTimeout;

	@Value("${transferwise.http.connection.timeout:5000}")
	private Integer httpConnectionTimeout;


	@Autowired
	FeignTransferClient feignTransferClient;

	@Bean
	public TransferClient transferClient() {
		return new TransferClient(feignTransferClient);
	}


	@Bean
	public KafkaMessageToTaskConverter processConfirmationsMessageToTaskConverter() {
		return new KafkaMessageToTaskConverter<>(DepositEvent.class, (event, cr, tr) -> {
					// If you return false, the message will be ignored, no task created. This can be used to filter out messages.
			// query init loading cache and see if it belongs to country in auto transfer list
					tr.setDataString(cr.value())
					.setType(BalanceServiceChannels.TaskType.DEPOSIT_TRANSACTION.name());
			return true;
		}, new IKafkaMessageHandler.Topic().setAddress("balance.transactionStep.deposit"));
	}

	@Bean
	@LoadBalanced
	@Qualifier("adsRestTemplate")
	RestTemplate adsRestTemplate(@Qualifier("oAuth2JwtResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(adsBaseUri)
				.build();
	}

	@Bean
	@LoadBalanced
	@Qualifier("payinRestTemplate")
	RestTemplate payinRestTemplate(@Qualifier("oAuth2JwtResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(payinBaseUri)
				.build();
	}

	@Bean
	@Qualifier("oAuth2JwtResourceDetails")
	ClientCredentialsResourceDetails oAuth2JwtResourceDetails() {
		ClientCredentialsResourceDetails resource = new ClientCredentialsResourceDetails();
		resource.setId("auto-transfer-jwt");
		resource.setAccessTokenUri(oAuth2TokenUrl);
		resource.setClientId(oAuth2ClientId);
		resource.setClientSecret(oAuth2ClientSecret);
		resource.setScope(Arrays.asList("read", "write"));
		resource.setGrantType(oAuth2GrantType);
		return resource;
	}


	@Bean
	IHttpClientBuilder httpClientBuilder() {
		return HttpClientBuilder.aBuilder()
				.connectionTimeoutMs(httpConnectionTimeout)
				.readTimeoutMs(httpRequestTimeout);
	}

	@Bean
	public Contract feignContract() {
		return new feign.Contract.Default();
	}
}
