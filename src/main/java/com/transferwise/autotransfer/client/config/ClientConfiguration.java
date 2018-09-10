package com.transferwise.autotransfer.client.config;

import com.transferwise.autotransfer.client.transfer.FeignTransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClient;
import com.transferwise.autotransfer.client.transfer.TransferClientImpl;
import com.transferwise.rest.RestTemplateBuilder;
import com.transferwise.rest.httpclient.IHttpClientBuilder;
import com.transferwise.rest.xrequestid.XRequestIdInterceptor;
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

	@Value("${transferwise.ads.baseUri:http://public}")
	private String publicBaseUri;

	@Value("${transferwise.payin.baseUri:http://balance-service}")
	private String balanceBaseUri;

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
		return new TransferClientImpl(feignTransferClient);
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
	@LoadBalanced
	@Qualifier("publicRestTemplate")
	RestTemplate publicRestTemplate(@Qualifier("oAuth2JwtResourceDetails") ClientCredentialsResourceDetails resourceDetails) {
		return RestTemplateBuilder.aBuilder()
				.withHttpClient(httpClientBuilder().build())
				.withInterceptor(new XRequestIdInterceptor())
				.withOauth(resourceDetails)
				.withBaseUrl(publicBaseUri)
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
}
