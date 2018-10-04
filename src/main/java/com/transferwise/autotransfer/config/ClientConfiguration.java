package com.transferwise.autotransfer.config;

import com.transferwise.autotransfer.client.balance.FeignBalanceClient;
import com.transferwise.autotransfer.client.transfer.FeignTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClientImpl;
import com.transferwise.balance.api.client.BalanceClientErrorDecoder;
import com.transferwise.balance.api.client.BalanceClientException;
import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.HttpClientBuilder;
import com.transferwise.rest.httpclient.IHttpClientBuilder;
import com.transferwise.rest.xrequestid.XRequestIdInterceptor;
import feign.Response;
import feign.codec.ErrorDecoder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.cloud.netflix.ribbon.RibbonClient;
import org.springframework.cloud.netflix.ribbon.RibbonClientConfiguration;
import org.springframework.cloud.netflix.ribbon.RibbonClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.client.token.grant.client.ClientCredentialsResourceDetails;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;


@Configuration
@RibbonClients({
		@RibbonClient(name = "monolith", configuration = RibbonClientConfiguration.class),
		@RibbonClient(name = "profile", configuration = RibbonClientConfiguration.class),
		@RibbonClient(name = "payin-service", configuration = RibbonClientConfiguration.class),
		@RibbonClient(name = "balance", configuration = RibbonClientConfiguration.class)
})
public class ClientConfiguration
{

	@Value("${transferwise.payin.baseUri:http://payin-service}")
	private String payinBaseUri;

	@Value("${transferwise.ninja.baseUri:http://monolith}")
	private String ninjasBaseUri;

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

	@Value("${transferwise.profile.baseUri:http://profile}")
	private String profileBaseUri;

	@Value("${transferwise.balance.baseUri:http://balance}")
	private String balanceBaseUri;

//	@Autowired
//	FeignBalanceClient feignBalanceClient;

	@Autowired
	FeignTransferClient feignTransferClient;


	@Bean
	TransferClient transferClient() {
		return new TransferClientImpl(feignTransferClient);
	}

/*	@Bean
	BalanceClient balanceClient() {
		return new CachingRestBalanceClient(balanceRestTemplate());
	}
*/


	@Bean
	@LoadBalanced
	@Qualifier("ninjasRestTemplate")
	RestTemplate ninjasRestTemplate(@Qualifier("oAuth2ResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(ninjasBaseUri)
				.build();
	}

	@Bean
	@LoadBalanced
	@Qualifier("profileRestTemplate")
	RestTemplate profileRestTemplate(@Qualifier("oAuth2JwtResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(profileBaseUri)
				.build();
	}

	@Bean
	@LoadBalanced
	@Qualifier("balanceRestTemplate")
	RestTemplate balanceRestTemplate(@Qualifier("oAuth2JwtResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(balanceBaseUri)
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
	public ErrorDecoder errorDecoder() {
		return new JwtClientErrorDecoder();
	}

	static class JwtClientErrorDecoder extends BalanceClientErrorDecoder {
		@Override
		public Exception decode(String methodKey, Response response) {
			BalanceClientException balanceClientException = (BalanceClientException) super.decode(methodKey, response);
			return new BalanceClientException(
					balanceClientException.getStatus(),
					methodKey,
					balanceClientException.getDetails()
			);
		}
	}

	@Bean
	@Qualifier("oAuth2JwtResourceDetails")
	ClientCredentialsResourceDetails oAuth2JwtResourceDetails() {
		ClientCredentialsResourceDetails resource = new ClientCredentialsResourceDetails();
		resource.setId("auto-transfer-jwt");
		resource.setAccessTokenUri(oAuth2TokenUrl);
		resource.setClientId(oAuth2ClientId);
		resource.setClientSecret(oAuth2ClientSecret);
		resource.setScope(Arrays.asList("read"));
		resource.setGrantType(oAuth2GrantType);
		return resource;
	}

	@Bean
	@Qualifier("oAuth2ResourceDetails")
	@ConfigurationProperties("security.oauth2.client")
	ClientCredentialsResourceDetails oAuth2ResourceDetails() {
		ClientCredentialsResourceDetails details = new ClientCredentialsResourceDetails();
		details.setClientId(oAuth2ClientId);
		details.setScope(Arrays.asList("read"));
		return details;
	}

	@Bean
	IHttpClientBuilder httpClientBuilder() {
		return HttpClientBuilder.aBuilder()
				.connectionTimeoutMs(httpConnectionTimeout)
				.readTimeoutMs(httpRequestTimeout);
	}
}
