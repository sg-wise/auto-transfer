package com.transferwise.autotransfer.receiveonly.service.hkd

import com.transferwise.account.interfaces.v2.AccountDetailsType
import com.transferwise.autotransfer.integration.TestFixtures
import com.transferwise.autotransfer.integration.common.BaseIntegrationSpec
import com.transferwise.autotransfer.model.CreateReceiveOnlyAccountRequest
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountService
import com.transferwise.autotransfer.receiveonly.service.ReceiveOnlyAccountValidationException
import com.transferwise.fx.payment.SiteCurrency
import com.transferwise.profile.interfaces.BusinessProfile
import com.transferwise.profile.interfaces.Profile
import org.apache.commons.lang.math.RandomUtils
import org.springframework.beans.factory.annotation.Autowired

import static org.mockito.ArgumentMatchers.any
import static org.mockito.Mockito.when

class HkdReceiveOnlyAccountServiceIntTest extends BaseIntegrationSpec {

    @Autowired
    ReceiveOnlyAccountService receiveOnlyAccountService;

    def "name mismatch"() {
        given:
            Long profileId = RandomUtils.nextLong()
            Profile profile = new BusinessProfile(id: profileId, businessName: "My Business")

            when(accountDetailsClient.createAccount(any())).thenReturn(TestFixtures.anAccount())
            when(profileClient.getProfileById(profileId)).thenReturn(profile)
            CreateReceiveOnlyAccountRequest request = TestFixtures.aReceiveOnlyAccountRequest("Another Business", SiteCurrency.HKD, AccountDetailsType.HongKongLocal)
        when:
            receiveOnlyAccountService.setReceiveOnlyBankAccountForProfile(profileId, request);
        then:
            def e = thrown(ReceiveOnlyAccountValidationException)
        and:
            e.error.fieldValidationErrors[0].path == ReceiveOnlyHkdAccountDetailsHandler.NAME_PATH
            e.error.fieldValidationErrors[0].code == ReceiveOnlyHkdAccountDetailsHandler.NAME_MISMATCH_CODE
    }

}
