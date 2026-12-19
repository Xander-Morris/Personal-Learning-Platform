package com.learningplatform.status;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.learningplatform.status.StatusResponse.State;

@RestController
@RequestMapping("/api/status")
class StatusController {

	private static final Logger log = LoggerFactory.getLogger(StatusController.class);

	private static final int VALIDATION_TIMEOUT_SECONDS = 2;

	private final DataSource dataSource;

	StatusController(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@GetMapping
	StatusResponse status() {
		return new StatusResponse(State.UP, databaseState());
	}

	private State databaseState() {
		try (Connection connection = dataSource.getConnection()) {
			return connection.isValid(VALIDATION_TIMEOUT_SECONDS) ? State.UP : State.DOWN;
		}
		catch (SQLException ex) {
			log.warn("Database is unavailable: {}", ex.getMessage());
			return State.DOWN;
		}
	}

}
