package com.unilearn.cours_service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
		"eureka.client.enabled=false",
		"spring.cloud.discovery.enabled=false"
})
@AutoConfigureMockMvc
class CoursServiceApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void exposesInstanceInfoForGatewayRouting() throws Exception {
		mockMvc.perform(get("/api/courses/instance-info"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.applicationName").value("cours-service"))
				.andExpect(jsonPath("$.port").value("8081"))
				.andExpect(jsonPath("$.priority").value("1"));
	}

}
