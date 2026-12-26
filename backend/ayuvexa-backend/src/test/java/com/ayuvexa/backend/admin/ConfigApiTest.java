package com.ayuvexa.backend.admin;

import static org.assertj.core.api.Assertions.assertThat;

import com.ayuvexa.backend.Api;
import com.ayuvexa.backend.ApiTest;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

@ApiTest
class ConfigApiTest {

	@LocalServerPort
	int port;

	@Test
	void publishesThePlanValues() {
		var reply = new Api(port).get("/config", null);
		assertThat(reply.status()).isEqualTo(200);
		var body = reply.body();
		assertThat(body.get("ranks")).hasSize(15);
		assertThat(body.at("/ranks/0/qualifyDp").asInt()).isEqualTo(2500);
		assertThat(body.at("/ranks/3").has("qualifyDp")).isFalse();
		assertThat(body.get("categories")).hasSize(6);
		assertThat(body.get("incentiveTypes")).as("without those that are off").hasSize(10);
		assertThat(body.at("/incentiveTypes/1").toString()).isEqualTo("{\"id\":\"direct-referral\","
				+ "\"name\":\"Direct Referral Bonus\",\"short\":\"On purchases by members you sponsor\",\"icon\":\"UserPlus\"}");
		assertThat(body.at("/activationPackages/0/id").asString()).isEqualTo("starter");
		assertThat(body.get("matchingIncomePerBv").asDouble()).isEqualTo(1.0);
		assertThat(body.get("matchingFrequency").asString()).isEqualTo("weekly");
		assertThat(body.get("matchingWeeklyCap").asInt()).isEqualTo(5000);
		assertThat(body.get("tdsRate").asDouble()).isEqualTo(0.02);
	}

	@Test
	void healthIsPublic() {
		var api = new Api(port);
		assertThat(api.get("/health", null).raw().body()).isEqualTo("{\"status\":\"UP\"}");
		assertThat(api.get("/actuator/health", null).status()).isEqualTo(200);
		assertThat(api.get("/actuator/env", null).status()).isEqualTo(401);
	}

}
