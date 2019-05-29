package com.transferwise.autotransfer.infrastructure.pipeline;

import com.transferwise.autotransfer.client.balance.BalanceClient;
import com.transferwise.autotransfer.client.balance.RestBalanceClient;
import com.transferwise.autotransfer.client.profile.ProfileClient;
import com.transferwise.balance.api.response.AccountResponse;
import com.transferwise.linking.event.DepositIssueFoundEvent;
import com.transferwise.profile.interfaces.PersonalProfile;
import com.transferwise.profile.interfaces.Profile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
public class DepositIssueTransferPipeline implements AutoTransferPipeline<DepositIssueFoundEvent> {

    @Autowired
    @Qualifier("non-cached")
    BalanceClient balanceClient;

    @Autowired
    @Qualifier("cached")
    ProfileClient profileClient;

    @Override
    public void process(DepositIssueFoundEvent event, UUID transferId) {
        log.info("processing message ... " + event.toString() );

        Profile profile = profileClient.getProfileById(event.getSenderProfileId());
        if(profile instanceof PersonalProfile){
            List<AccountResponse> accounts = balanceClient.getAccountsByProfileId(profile.getId());
            accounts = accounts.stream().filter(x -> x.isActive()).collect(Collectors.toList());
        }
    }
}
