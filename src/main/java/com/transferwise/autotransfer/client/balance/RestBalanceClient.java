package com.transferwise.autotransfer.client.balance;

public class RestBalanceClient {}

/*

@Slf4j
@Component


public class RestBalanceClient implements BalanceClient {

	/*private RestTemplate restTemplate;

	@Autowired
	public RestBalanceClient(@Qualifier("balanceRestTemplate") RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	private final LoadingCache<Integer, List<Country>> receiveOnlyCountryCache = null;

	private static final long BALANCE_CALLS_UPDATE_INTERVAL = 3600L;

//	@Autowired
//	private FeignBalanceClient feignBalanceClient;

	@Autowired
	public CachingRestBalanceClient(FeignBalanceClient feignBalanceClient) {
		this.feignBalanceClient = feignBalanceClient;
		this.receiveOnlyCountryCache = Caffeine.newBuilder()
				.maximumSize(1)
				.ticker(Ticker.systemTicker())
				.refreshAfterWrite(BALANCE_CALLS_UPDATE_INTERVAL, TimeUnit.MILLISECONDS)
				.build(id -> loadCountries());

	}


	@Scheduled(initialDelay = 0, fixedRate = BALANCE_CALLS_UPDATE_INTERVAL)
	void refresh() {
		receiveOnlyCountryCache.get(0);
	}

	@Retryable(value = {Exception.class}, maxAttempts = 3, backoff = @Backoff(delay = 100, multiplier = 10))
	public List<Country> getAutoTransferEnabledCountries(){
		List<Country> countries = Arrays.stream(Country.values()).filter(this::isCountryReceiveOnlyEligible).collect(Collectors.toList());
		return countries;
	}

	@Override
	public boolean isReceiveOnlyCountry(Country country) {
		return receiveOnlyCountryCache.get(0).contains(country);
	}

		private List<Country> loadCountries() {
		log.info("Fetching Auto Transfer enabled countries from Balance service");
		return getAutoTransferEnabledCountries();
	}



	@Override
	public boolean isCountryReceiveOnlyEligible(Country country) {
		try {
			String defaultRecipient = restTemplate.getForObject("v1/eligibility?country={country}", String.class,
					country.countryISO2code());

			return true;
			// return feignBalanceClient.getEligibilityForCountry(country.countryISO2code()).isEligible();
		} catch (ClientErrorException e) {
			// throw new BalanceClientException(e, e.status());
		}
		return false;
	}
}*/
