package com.quizblitz.dto.response;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data @AllArgsConstructor
public class JoinGameResponse {
    private String sessionId;
    private String playerId;
}
