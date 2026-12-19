package com.learningplatform.status;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StatusController.class)
class StatusControllerTests {

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private DataSource dataSource;

	@Test
	void reportsDatabaseUpWhenConnectionIsValid() throws Exception {
		givenConnectionValidity(true);
		expectDatabase("UP");
	}

	@Test
	void reportsDatabaseDownWhenConnectionIsInvalid() throws Exception {
		givenConnectionValidity(false);
		expectDatabase("DOWN");
	}

	@Test
	void reportsDatabaseDownWhenConnectingFails() throws Exception {
		given(dataSource.getConnection()).willThrow(new SQLException("connection refused"));
		expectDatabase("DOWN");
	}

	private void givenConnectionValidity(boolean valid) throws SQLException {
		Connection connection = mock(Connection.class);
		given(connection.isValid(anyInt())).willReturn(valid);
		given(dataSource.getConnection()).willReturn(connection);
	}

	private void expectDatabase(String state) throws Exception {
		mvc.perform(get("/api/status"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.backend").value("UP"))
			.andExpect(jsonPath("$.database").value(state));
	}

}
