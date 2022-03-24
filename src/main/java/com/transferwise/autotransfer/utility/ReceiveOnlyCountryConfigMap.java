package com.transferwise.autotransfer.utility;

import com.transferwise.common.domain.Country;
import com.transferwise.fx.payment.SiteCurrency;
import com.transferwise.publictransfer.api.TransferAttribute;
import com.transferwise.transfer.api.entity.enums.TransferAttributeType;
import com.transferwise.transfer.api.entity.enums.TransferAttributeValue;
import lombok.Builder;
import lombok.Getter;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.transferwise.common.domain.Country.IN;
import static com.transferwise.fx.payment.SiteCurrency.INR;

@UtilityClass
public class ReceiveOnlyCountryConfigMap {

	private static final Map<Country, CountryConfig> countryConfigMap =
			Map.of(
					IN, CountryConfig.builder()
					                 .payoutCurrency(INR)
					                 .additionalTransferAttributes(
							                 Set.of(new TransferAttribute(TransferAttributeType.INITIATION_FLOW.name(),
							                                              TransferAttributeValue.RECEIVE_INR_TRANSFER.name())))
					                 .build()
			      );


	public static Optional<CountryConfig> getConfig(Country country) {
		return Optional.ofNullable(countryConfigMap.get(country));
	}

	@Builder
	@Getter
	public static class CountryConfig {
		@NonNull
		private final SiteCurrency payoutCurrency;
		@Builder.Default
		private final Set<TransferAttribute> additionalTransferAttributes
				= Collections.emptySet();
	}
}
