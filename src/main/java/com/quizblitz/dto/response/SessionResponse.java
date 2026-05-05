package com.quizblitz.dto.response;
import com.quizblitz.entity.GameSession;
import lombok.Data;
import java.util.List;

@Data
public class SessionResponse {
    private String id;
    private String quizId;
    private String hostId;
    private String gamePin;
    private String status;
    private int currentQuestionIndex;
    private List<PlayerResponse> players;

    public static SessionResponse from(GameSession s) {
        var r = new SessionResponse();
        r.id = s.getId(); r.quizId = s.getQuiz().getId();
        r.hostId = s.getHost().getId(); r.gamePin = s.getGamePin();
        r.status = s.getStatus().name(); r.currentQuestionIndex = s.getCurrentQuestionIndex();
        r.players = s.getPlayers().stream().map(PlayerResponse::from).toList();
        return r;
    }
}
