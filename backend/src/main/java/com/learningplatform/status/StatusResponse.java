package com.learningplatform.status;

public record StatusResponse(State backend, State database) {

	public enum State {
		UP, DOWN
	}

}
