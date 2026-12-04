package com.yrootlab.onmaru.persistence.operations;

import com.yrootlab.onmaru.operations.admission.AdmissionStore;
import com.yrootlab.onmaru.persistence.operations.admission.JdbcAdmissionStore;
import com.yrootlab.onmaru.operations.credit.MonthlyCreditLedger;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcMonthlyCreditLedger;
import com.yrootlab.onmaru.operations.credit.JourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyCreditTransactionCoordinator;
import com.yrootlab.onmaru.operations.credit.JourneyRunCreditProjectionReader;
import com.yrootlab.onmaru.persistence.operations.credit.JdbcJourneyRunCreditProjectionReader;
import com.yrootlab.onmaru.operations.transaction.TransactionCoordinator;
import com.yrootlab.onmaru.persistence.operations.transaction.JdbcTransactionCoordinator;
import java.time.Clock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class AdmissionPersistenceConfiguration {

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean(TransactionCoordinator.class)
    TransactionCoordinator jdbcTransactionCoordinator(DataSource dataSource) {
        return new JdbcTransactionCoordinator(dataSource);
    }

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean(AdmissionStore.class)
    AdmissionStore jdbcAdmissionStore(DataSource dataSource) {
        return new JdbcAdmissionStore(dataSource);
    }

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean(MonthlyCreditLedger.class)
    MonthlyCreditLedger jdbcMonthlyCreditLedger(DataSource dataSource, Clock clock) {
        return new JdbcMonthlyCreditLedger(dataSource, clock);
    }

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean(JourneyCreditTransactionCoordinator.class)
    JourneyCreditTransactionCoordinator jdbcJourneyCreditTransactionCoordinator(DataSource dataSource, Clock clock) {
        return new JdbcJourneyCreditTransactionCoordinator(dataSource, clock);
    }

    @Bean
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnMissingBean(JourneyRunCreditProjectionReader.class)
    JourneyRunCreditProjectionReader journeyRunCreditProjectionReader(DataSource dataSource) {
        return new JdbcJourneyRunCreditProjectionReader(dataSource);
    }
}
