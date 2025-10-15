package com.transferwise.autotransfer.model

import spock.lang.Specification
import spock.lang.Unroll

class AutoDefundPartnerConfigSpec extends Specification {

    @Unroll
    def "should successfully create AutoDefundPartnerConfig with valid cron expression '#cronExpr'"() {
        when:
            def config = AutoDefundPartnerConfig.builder()
                .partnerId("partner-1")
                .profileId(123L)
                .balanceIdToRecipientId([1001L: 2001L])
                .balanceIdToDefundThreshold([1001L: new BigDecimal("1000.00")])
                .balanceIdToDefundCron([1001L: cronExpr])
                .build()

        then:
            noExceptionThrown()
            config != null

        where:
            cronExpr << [
                "0 0 12 * * *",         // Every day at noon
                "0 15 10 ? * *",        // Every day at 10:15am
                "0 0 15 10 * ?",        // Every day at 10:15am during 2023
                "0 0/5 14 * * ?",       // Every 5 minutes starting at 2pm and ending at 2:55pm, every day
                "0 15 10 15 * ?",       // At 10:15am on the 15th day of every month
                "0 15 10 L * ?"         // At 10:15am on the last day of every month
            ]
    }

    @Unroll
    def "should throw IllegalArgumentException for invalid cron expression '#cronExpr'"() {
        when:
            AutoDefundPartnerConfig.builder()
                .partnerId("partner-1")
                .profileId(123L)
                .balanceIdToRecipientId([1001L: 2001L])
                .balanceIdToDefundThreshold([1001L: new BigDecimal("1000.00")])
                .balanceIdToDefundCron([1001L: cronExpr])
                .build()

        then:
            def exception = thrown(IllegalArgumentException)
            exception.message.contains("Invalid cron expression for balanceId 1001")

        where:
            cronExpr << [
                "invalid cron",        // Completely invalid format
                "0 0 25 * * *",        // Invalid hour (25)
                "0 61 12 * * *",       // Invalid minute (61)
                "0 15 10 32 * *",      // Invalid day of month (32)
                "0 15 10 * 13 *",      // Invalid month (13)
                "0 15 10 * * 8"        // Invalid day of week (8)
            ]
    }

    def "should validate multiple cron expressions in map"() {
        when:
            AutoDefundPartnerConfig.builder()
                .partnerId("partner-1")
                .profileId(123L)
                .balanceIdToRecipientId([1001L: 2001L, 1002L: 2002L])
                .balanceIdToDefundThreshold([1001L: new BigDecimal("1000.00"), 1002L: new BigDecimal("2000.00")])
                .balanceIdToDefundCron([1001L: "0 15 10 ? * *", 1002L: "invalid cron"])
                .build()

        then:
            def exception = thrown(IllegalArgumentException)
            exception.message.contains("Invalid cron expression for balanceId 1002")
    }

    def "should validate all cron expressions and fail with first invalid one"() {
        when:
            AutoDefundPartnerConfig.builder()
                .partnerId("partner-1")
                .profileId(123L)
                .balanceIdToRecipientId([1001L: 2001L, 1002L: 2002L, 1003L: 2003L])
                .balanceIdToDefundThreshold([
                    1001L: new BigDecimal("1000.00"),
                    1002L: new BigDecimal("2000.00"),
                    1003L: new BigDecimal("3000.00")
                ])
                .balanceIdToDefundCron([
                    1001L: "0 15 10 ? * *",
                    1002L: "invalid cron",
                    1003L: "also invalid"
                ])
                .build()

        then:
            def exception = thrown(IllegalArgumentException)
            exception.message.contains("Invalid cron expression for balanceId 1002")
            // Should fail on the first invalid cron expression it encounters
    }
}
