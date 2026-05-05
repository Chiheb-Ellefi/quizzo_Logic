package com.quizblitz.controller;

import com.quizblitz.dto.request.*;
import com.quizblitz.dto.response.*;
import com.quizblitz.entity.User;
import com.quizblitz.service.AnonymousGameService;
import com.quizblitz.service.GameService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;
    private final AnonymousGameService anonymousGameService;
    private final com.quizblitz.websocket.GameWebSocketHandler webSocketHandler;

    // ── Authenticated game management ────────────────────────────────────────

    @PostMapping("/create")
    public ResponseEntity<CreateGameResponse> create(@Valid @RequestBody CreateGameRequest req,
                                                     @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(gameService.createSession(req, user));
    }

    /** Authenticated join — stamps userId on the player row for stats tracking */
    @PostMapping("/join")
    public ResponseEntity<JoinGameResponse> join(@Valid @RequestBody JoinGameRequest req,
                                                 @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(gameService.joinSession(req, user));
    }

    /**
     * POST /api/games/join-anonymous  — no JWT required (permitted in SecurityConfig)
     * Lets any player join a lobby using only a PIN + nickname + optional avatar.
     */
    @PostMapping("/join-anonymous")
    public ResponseEntity<AnonymousJoinResponse> joinAnonymous(
            @Valid @RequestBody AnonymousJoinRequest req) {
        return ResponseEntity.ok(anonymousGameService.joinAnonymous(req));
    }

    @GetMapping("/{sessionId}")
    public ResponseEntity<SessionResponse> getSession(@PathVariable String sessionId) {
        return ResponseEntity.ok(gameService.getSession(sessionId));
    }

    @PostMapping("/{sessionId}/start")
    public ResponseEntity<SessionResponse> start(@PathVariable String sessionId,
                                                 @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(gameService.startGame(sessionId, user));
    }

    @GetMapping("/{sessionId}/current-question")
    public ResponseEntity<QuestionResponse> currentQuestion(@PathVariable String sessionId) {
        return ResponseEntity.ok(gameService.getCurrentQuestion(sessionId));
    }

    @PostMapping("/{sessionId}/answer")
    public ResponseEntity<AnswerResultResponse> submitAnswer(@PathVariable String sessionId,
                                                             @Valid @RequestBody SubmitAnswerRequest req) {
        AnswerResultResponse res = gameService.submitAnswer(sessionId, req);
        if (gameService.checkAllPlayersAnswered(sessionId)) {
            gameService.finalizeRoundScores(sessionId);
            webSocketHandler.broadcast(sessionId, "{\"type\": \"ALL_PLAYERS_ANSWERED\"}");
        }
        return ResponseEntity.ok(res);
    }

    @PostMapping("/{sessionId}/next")
    public ResponseEntity<SessionResponse> next(@PathVariable String sessionId,
                                                @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(gameService.nextQuestion(sessionId, user));
    }

    @GetMapping("/{sessionId}/leaderboard")
    public ResponseEntity<LeaderboardResponse> leaderboard(@PathVariable String sessionId) {
        return ResponseEntity.ok(gameService.getLeaderboard(sessionId));
    }

    @GetMapping("/{sessionId}/results")
    public ResponseEntity<LeaderboardResponse> results(@PathVariable String sessionId) {
        return ResponseEntity.ok(gameService.getResults(sessionId));
    }
}
