package com.quizblitz.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data @AllArgsConstructor
public class AnonymousJoinResponse {
    private String sessionId;
    private String quizId;
    private AnonymousPlayerDto player;
    private String message;

    @Data @AllArgsConstructor
    public static class AnonymousPlayerDto {
        private String id;
        private String nickname;
        private String avatarUrl;
        private int score;
    }
}
