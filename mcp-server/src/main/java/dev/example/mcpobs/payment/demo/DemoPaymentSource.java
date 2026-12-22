package dev.example.mcpobs.payment.demo;

import dev.example.mcpobs.core.SourcesProperties;
import dev.example.mcpobs.payment.AbstractPaymentClient;
import io.grpc.inprocess.InProcessChannelBuilder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Demo-payment: тот же клиентский код, что в real, но канал — InProcessChannelBuilder
 * на PaymentStubServer. Только цель отличается (in-process:). Дедлайн — из properties.
 */
@Component
@Profile("demo")
public class DemoPaymentSource extends AbstractPaymentClient {

    public DemoPaymentSource(SourcesProperties props) {
        super(InProcessChannelBuilder.forName(PaymentStubServer.NAME).directExecutor().build(),
                props.payment().deadline());
    }
}
