package com.transferwise.autotransfer.infrastructure.service;

import com.transferwise.autotransfer.config.ExcessMoneyRefundRule;
import com.transferwise.autotransfer.model.ExcessMoney;
import com.transferwise.autotransfer.model.notification.CreateMessageCommand;
import com.transferwise.profile.interfaces.Profile;
import com.wise.balance.interfaces.vo.MoneyValue;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationHandlerService {
    public CreateMessageCommand getBalanceLimitExceedAccountRestrictionCommand(ExcessMoney excessMoney) {
        Profile profile = excessMoney.getProfile();
        Map<String, Object> payload = Map.of(
            "locale", profile.getAddress().getCountryIso2Code()
        );

        return CreateMessageCommand.builder()
            .notificationId(excessMoney.getTriggeredRule().getMcaDeactivatedNotificationId())
            .userId(profile.getUserId())
            .id(UUID.randomUUID().toString())
            .profileId(profile.getId())
            .payload(payload)
            .build();
    }


    public CreateMessageCommand getMissingExternalAccountNotificationCommand(Profile profile, ExcessMoney excessMoney) {
        MoneyValue excessAmount = excessMoney.getExcessAmount();
        ExcessMoneyRefundRule triggeredRule = excessMoney.getTriggeredRule();

        Map<String, Object> payload = Map.of(
            "excessAmount", Map.of(
                "amount", excessAmount.getValue(),
                "currency", excessAmount.getCurrency().getCode()
            ),
            "locale", profile.getAddress().getCountryIso2Code()
        );

        return CreateMessageCommand.builder()
            .notificationId(triggeredRule.getMissingExcessRecipientNotificationId())
            .userId(profile.getUserId())
            .id(UUID.randomUUID().toString())
            .profileId(profile.getId())
            .payload(payload)
            .build();
    }
}
