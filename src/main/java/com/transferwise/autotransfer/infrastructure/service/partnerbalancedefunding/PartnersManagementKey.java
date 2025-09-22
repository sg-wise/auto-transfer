package com.transferwise.autotransfer.infrastructure.service.partnerbalancedefunding;

import lombok.experimental.UtilityClass;

@UtilityClass
public class PartnersManagementKey {

    public static final String ITEM_KEY_AUTO_DEFUNDING_ENABLED = "balance-auto-defunding-enabled";
    public static final String ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_CRON = "balance-id-to-defunding-cron";
    public static final String ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_THRESHOLD = "balance-id-to-target-defunding-threshold";
    public static final String ITEM_KEY_BALANCE_ID_TO_AUTO_DEFUNDING_RECIPIENT_ID = "balance-id-to-defunding-recipient-id";
    public static final String ITEM_KEY_AUTO_DEFUNDING_PROFILE_ID = "balance-auto-defunding-profile-id";
}
