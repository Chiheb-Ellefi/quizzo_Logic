package com.quizblitz.dto.response;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data @AllArgsConstructor
public class CreateGameResponse {
    private String sessionId;
    private String gamePin;
}
