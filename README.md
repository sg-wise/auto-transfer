# auto-transfer

The service is responsible for creating transfers automatically when it is required to move customers money from/to balance or to refund.

## Supported flows

### Deposits without active Transfer
Owner: GBP team

Product: Send Money (indirectly Receive and Ops product)

Scenario: Customer sends the deposit without setting up a transfer. The money has to be refunded or credited to balance if available in the currency.

Trigger event: `DepositIssueFoundEvent` with type `DEPO_NO_ORDER` from linking or rest call from manual UI.

Action: Create a same currency transfer that auto credits to customer's balance or refunds the deposit. Notification is sent to customer to explain the automation.

##### Criteria of crediting to balance
- Profile must have active balance in the currency
- Customer with Singaporean address must have an excess refund account
- Currency is not excluded from balance topup
- Topup fee is not higher than 20% of the deposit
- Quote and transfer creation is successful (there can be regional validations)
- :warning: BRL transfers use USD as target currency (BRL->BRL is not supported in TransferValidation) must be fixed by Latam Team

##### Refund
Refund is the fallback if balance crediting is not possible. It is free of fee and skips all validations.

##### UI support for manual handling
When the deposit doesn't have PREF or received to a non-escrow account, the owner profile cannot be identified automatically with high confidence.
A UI has been build that allows payment OPS to manually define deposit owner.

[JIRA](https://transferwise.atlassian.net/browse/PRIN-529),
[UI Code](https://github.com/transferwise/ninjas2/commit/fe26a15835ad57e3bcc7cab32c5f7e25d1fa5b65),
[Payload DTO](https://github.com/transferwise/ninjas2/blob/master/src/modules/linking/model/CreateAutoTransferDTO.ts),
[Rest endpoint](src/main/java/com/transferwise/autotransfer/api/DepositIssueController.java)

### Autorefund on batch reference mismatch
Owner: Business batch payments team

Product: Batch payments, XERO

Scenario: Customer has a batch payment setup with a given BREF reference. Customer mistakenly sends the deposit with a previously used BREF or different amount. The deposit is refunded automatically.

Trigger event: `DepositIssueFoundEvent` with type `B_REF_MISMATCH` from linking.

Action: Create a refund transfer and send notification to customer.

### Balance fallback for deposits landed on escrow
Owner: GBP team

Product: Payments via Balances

Scenario: Customer has a Send Order setup that is funded from balance when money is credited. However by accident customer (or 3rd party) sends the money to escrow account instead of the balance deposit account.

Trigger event: `DepositIssueFoundEvent` with type `BALANCE_FALLBACK` from linking.

Action: Create a 3rd party balance topup transfer and move the money to balance.

### Daily refunds of excess money from balance
Owner: INR team

Scenario: Customers with Singaporean address cannot hold money on their balance above a certain limit by the end of the day and must define an excess money refund account.

Trigger event: Scheduled TwTask that runs at 2PM Singaporean time.

Action: The excess above the limit is transferred automatically to the provided refund accounts.

### Refunding money that was credited to a "receive_only" balance
Owner: INR team

Product: INR Receive product (and scheduled transfers in the future)

Scenario: Money credited to a `RECEIVE_ONLY` type of balance account where deposits cannot be held and need to be automatically transferred forward.

Trigger event: `DepositEvent` from balance service.

Action: Automatically transfer to defaultRecipient of the account.


![alt text](https://github.com/transferwise/auto-transfer/blob/master/assets/general.jpg)

## Running locally

Launch postgres, zookeeper and kafka:

```docker-compose -f ./docker/docker-compose.yml up```

Launch application:

```./gradlew bootRun```
