package com.quizblitz.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizblitz.dto.response.LeaderboardResponse;
import com.quizblitz.dto.response.QuestionResponse;
import com.quizblitz.entity.GameSession;
import com.quizblitz.repository.GameSessionRepository;
import com.quizblitz.service.GameService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@RequiredArgsConstructor
public class GameWebSocketHandler extends TextWebSocketHandler {

    private final GameService gameService;
    private final GameSessionRepository gameSessionRepository;
    private final ObjectMapper objectMapper;

    // Map of sessionId -> list of connected websockets
    private final Map<String, List<WebSocketSession>> sessionConnections = new ConcurrentHashMap<>();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String sessionId = extractSessionId(session);
        sessionConnections.computeIfAbsent(sessionId, k -> new CopyOnWriteArrayList<>()).add(session);
        
        // Broadcast that a player joined or state changed
        broadcast(sessionId, "{\"type\": \"PLAYER_JOINED\"}");
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        JsonNode json = objectMapper.readTree(payload);
        String action = json.has("action") ? json.get("action").asText() : "";
        String sessionId = extractSessionId(session);

        GameSession gameSession = gameSessionRepository.findById(sessionId).orElse(null);
        if (gameSession == null) return;

        switch (action) {
            case "START_GAME":
                try {
                    gameService.startGame(sessionId, gameSession.getHost());
                    broadcast(sessionId, "{\"type\": \"GAME_STARTED\"}");
                    
                    QuestionResponse q = gameService.getCurrentQuestion(sessionId);
                    broadcast(sessionId, "{\"type\": \"QUESTION_ACTIVE\", \"question\": " + objectMapper.writeValueAsString(q) + "}");
                } catch (Exception e) {
                    e.printStackTrace();
                }
                break;

            case "NEXT_QUESTION":
                try {
                    // First show leaderboard for the previous question
                    LeaderboardResponse leaderboard = gameService.getLeaderboard(sessionId);
                    broadcast(sessionId, "{\"type\": \"LEADERBOARD_UPDATED\", \"leaderboard\": " + objectMapper.writeValueAsString(leaderboard) + "}");
                    
                    // Add a small delay for players to see the leaderboard? 
                    // Actually, usually NEXT_QUESTION goes straight to next question.
                    // But if they want leaderboard, maybe the client polls it.
                    
                    gameService.nextQuestion(sessionId, gameSession.getHost());
                    GameSession updatedSession = gameSessionRepository.findById(sessionId).orElse(null);
                    
                    if (updatedSession != null && updatedSession.getStatus() == GameSession.Status.FINISHED) {
                        LeaderboardResponse finalResults = gameService.getResults(sessionId);
                        broadcast(sessionId, "{\"type\": \"GAME_FINISHED\", \"results\": " + objectMapper.writeValueAsString(finalResults) + "}");
                        closeSessionSockets(sessionId);
                    } else {
                        QuestionResponse q = gameService.getCurrentQuestion(sessionId);
                        broadcast(sessionId, "{\"type\": \"QUESTION_ACTIVE\", \"question\": " + objectMapper.writeValueAsString(q) + "}");
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                }
                break;
                
            case "SHOW_LEADERBOARD":
                try {
                    LeaderboardResponse leaderboard = gameService.getLeaderboard(sessionId);
                    broadcast(sessionId, "{\"type\": \"LEADERBOARD_UPDATED\", \"leaderboard\": " + objectMapper.writeValueAsString(leaderboard) + "}");
                } catch (Exception e) {
                    e.printStackTrace();
                }
                break;
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        String sessionId = extractSessionId(session);
        List<WebSocketSession> sessions = sessionConnections.get(sessionId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                sessionConnections.remove(sessionId);
            }
        }
    }

    public void broadcast(String sessionId, String message) {
        List<WebSocketSession> sessions = sessionConnections.get(sessionId);
        if (sessions != null) {
            for (WebSocketSession s : sessions) {
                if (s.isOpen()) {
                    try {
                        s.sendMessage(new TextMessage(message));
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    public void closeSessionSockets(String sessionId) {
        List<WebSocketSession> sessions = sessionConnections.remove(sessionId);
        if (sessions != null) {
            for (WebSocketSession s : sessions) {
                if (s.isOpen()) {
                    try {
                        s.close(CloseStatus.NORMAL);
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
        }
    }

    public void broadcastLeaderboard(String sessionId) {
        try {
            LeaderboardResponse leaderboard = gameService.getLeaderboard(sessionId);
            broadcast(sessionId, "{\"type\": \"LEADERBOARD_UPDATED\", \"leaderboard\": " + objectMapper.writeValueAsString(leaderboard) + "}");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private String extractSessionId(WebSocketSession session) {
        // e.g., /api/games/ws/abc-123
        String path = session.getUri().getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }
}
