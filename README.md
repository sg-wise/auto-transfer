# auto-transfer
Auto-Transfer listens to deposit events in balance and automatically transfers to defaultRecipient for the account. This is for RECEIVE_ONLY type of borderless account where deposits cannot be held and need to be automatically transferred. 

Initially developed to support INR Receive product and then with scheduled transfers in the future. 

![alt text](https://github.com/transferwise/auto-transfer/blob/master/assets/general.jpg)

## Running locally

Launch postgres, zookeeper and kafka:

```docker-compose -f ./docker/docker-compose.yml up```

Launch application:

```./gradlew bootRun```
