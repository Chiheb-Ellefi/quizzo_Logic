package com.quizblitz.dto.response;
import lombok.AllArgsConstructor;
import lombok.Data;
import java.util.List;

@Data @AllArgsConstructor
public class LeaderboardResponse {
    private String sessionId;
    private boolean isFinal;
    private List<PlayerResponse> players;
}
