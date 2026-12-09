package cn.org.openbanking.dcc.app.platform;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The fake gateway is a fallback. Conditions live on the factory method because
 * {@code @ConditionalOnMissingBean} on a scanned {@code @Component} sees its own bean definition
 * and would back off even when no other gateway exists.
 */
@Configuration(proxyBeanMethods = false)
public class PaymentGatewayConfiguration {

    @Bean
    @ConditionalOnProperty(name = "dcc.payment.provider", havingValue = "fake", matchIfMissing = true)
    @ConditionalOnMissingBean(PaymentGateway.class)
    public FakePaymentGateway fakePaymentGateway() {
        return new FakePaymentGateway();
    }
}
