package dev.example.mcpobs.config;

import dev.example.mcpobs.agent.AgentProperties;
import dev.example.mcpobs.audit.AuditProperties;
import dev.example.mcpobs.core.SourcesPayment;
import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.payment.demo.InboxStore;
import dev.example.mcpobs.payment.demo.PaymentStubServer;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import java.util.Set;

@Configuration
@EnableConfigurationProperties({SourcesProperties.class, AgentProperties.class, AuditProperties.class})
public class AppConfig {

    @Bean
    public SqlGuardPolicy clickHouseSqlGuardPolicy(SourcesProperties props) {
        return new SqlGuardPolicy(props.clickhouse().rowLimit(), Set.of("payments"));
    }

    @Bean
    public SqlGuardPolicy trinoSqlGuardPolicy(SourcesProperties props) {
        // Дефолт префикса задаётся в компактном конструкторе SourcesTrino
        return new SqlGuardPolicy(props.trino().maxRows(), Set.of(
                props.trino().catalogPrefix() + ".orders.daily_revenue",
                props.trino().catalogPrefix() + ".orders.top_users"));
    }

    @Bean(destroyMethod = "close")
    @Profile("demo")
    public PaymentStubServer paymentStubServer(InboxStore inboxStore, SourcesProperties props) throws Exception {
        SourcesPayment cfg = props.payment();
        PaymentStubServer server = new PaymentStubServer(
                inboxStore,
                Set.copyOf(cfg.allowedCurrencies()),
                cfg.workerDelay().toMillis(),
                cfg.streamLimit());
        server.start();
        return server;
    }
}
