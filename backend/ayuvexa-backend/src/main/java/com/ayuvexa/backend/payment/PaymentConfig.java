package com.ayuvexa.backend.payment;

import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(RazorpayProperties.class)
class PaymentConfig {

	@Bean
	PaymentGateway paymentGateway(RazorpayProperties properties) {
		if (properties.mock()) {
			LoggerFactory.getLogger(PaymentConfig.class).warn("Payments are in MOCK mode: orders are confirmed without any money");
			return new MockGateway(properties.keyId());
		}
		return new RazorpayGateway(properties);
	}

}
