package com.transferwise.autotransfer.client.profile;

import com.transferwise.autotransfer.config.UtilityConfig
import com.transferwise.common.domain.Country;
import com.transferwise.common.mapper.JsonConverter
import com.transferwise.profile.interfaces.Address
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import feign.FeignException;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer

import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

public class RestPayinClientTest {
	public static final long PROFILE_ID = 7
	public static final long USER_ID = 123

	String baseUrl
	MockWebServer mockServer
	RestProfileClient restProfileClient
	JsonConverter jsonConverter = new UtilityConfig().jsonConverter()

	def setup() {
		mockServer = new MockWebServer()
		baseUrl = "http://${mockServer.getHostName()}:${mockServer.getPort()}"
		FeignProfileClient feignProfileClient = aFeignClient(FeignProfileClient.class, baseUrl)
		restProfileClient = new RestProfileClient(feignProfileClient)
	}


	def "profileBelongsToUser should return the correct roles"() {
		given:
		def profiles = [aPersonalProfileResponse(PROFILE_ID, "BB", "King")]

		and:
		mockServer.enqueue(new MockResponse().setBody(jsonConverter.fromObject(profiles)))

		when:
		def response = restProfileClient.profileBelongsToUser(PROFILE_ID, USER_ID)
		def request = mockServer.takeRequest(3, TimeUnit.SECONDS)

		then:
		response

		request.getPath() == "/v2/users/${USER_ID}/profiles/".toString()
	}

	def "profileBelongsToUser should propagate exception in case of error"() {
		given:
		mockServer.enqueue(new MockResponse().setResponseCode(500))

		when:
		restProfileClient.profileBelongsToUser(PROFILE_ID, USER_ID)

		then:
		thrown(FeignException)
	}

	def "catch NullPointerException when address extraction fails"() {
		given:
		FeignProfileClient feignProfileClient = org.mockito.Mock(FeignProfileClient.class)
		feignProfileClient.getProfile(_) >> aProfileResponse(PROFILE_ID, "BB", "King", anAddressDtoWithNullValues())
		restProfileClient = new RestProfileClient(feignProfileClient)

		when:
		restProfileClient.getProfileForId(PROFILE_ID)

		then:
		NullPointerException exception = thrown()
		exception.getMessage().contains("has null fields")
	}

	static Profile aProfileResponse(Long id = 1,
	                                        String firstName = "Jane",
	                                        String lastName = "Doe",
	                                        Address address = anAddressDto()) {
		return PersonalProfile.builder()
				.id(id)
				.userId(1)
				.address(address)
				.firstName(firstName)
				.lastName(lastName)
				.email('jane.doe@example.com')
				.createdAt(LocalDateTime.now())
				.updatedAt(LocalDateTime.now())
				.build()
	}


	static Address anAddressDto() {
		new Address(addressFirstLine: "address line 1", city: "Mumbai", postCode: "999999",
				countryIso2Code: Country.IN.countryISO2code(), countryIso3Code: Country.IN.countryISO3code(),
				stateCode: null)
	}
}
