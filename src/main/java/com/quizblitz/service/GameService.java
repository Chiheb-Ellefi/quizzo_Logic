package com.quizblitz.service;

import com.quizblitz.dto.request.*;
import com.quizblitz.dto.response.*;
import com.quizblitz.entity.*;
import com.quizblitz.repository.*;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class GameService {

    private final GameSessionRepository sessionRepository;
    private final PlayerRepository playerRepository;
    private final AnswerRepository answerRepository;
    private final QuizService quizService;
    private final SecureRandom random = new SecureRandom();

    public CreateGameResponse createSession(CreateGameRequest req, User host) {
        Quiz quiz = quizService.findOrThrow(req.getQuizId());
        String pin = generatePin();

        GameSession session = GameSession.builder()
                .quiz(quiz)
                .host(host)
                .gamePin(pin)
                .build();

        session = sessionRepository.save(session);
        return new CreateGameResponse(session.getId(), pin);
    }

    public JoinGameResponse joinSession(JoinGameRequest req, User user) {
        GameSession session = sessionRepository.findByGamePin(req.getPin())
                .orElseThrow(() -> new EntityNotFoundException("No game with PIN " + req.getPin()));

        if (session.getStatus() != GameSession.Status.LOBBY)
            throw new IllegalStateException("Game has already started");

        Player player = Player.builder()
                .nickname(req.getNickname())
                .session(session)
                // stamp userId for registered players so stats can be computed
                .userId(user != null ? user.getId() : null)
                .build();

        player = playerRepository.save(player);
        return new JoinGameResponse(session.getId(), player.getId());
    }

    @Transactional(readOnly = true)
    public SessionResponse getSession(String sessionId) {
        return SessionResponse.from(findSession(sessionId));
    }

    public SessionResponse startGame(String sessionId, User requester) {
        GameSession session = findSession(sessionId);
        assertHost(session, requester);
        if (session.getStatus() != GameSession.Status.LOBBY)
            throw new IllegalStateException("Game is not in LOBBY state");

        session.setStatus(GameSession.Status.ACTIVE);
        session.setCurrentQuestionIndex(0);
        session.getPlayers().forEach(p -> p.setHasAnswered(false));
        return SessionResponse.from(sessionRepository.save(session));
    }

    @Transactional(readOnly = true)
    public QuestionResponse getCurrentQuestion(String sessionId) {
        GameSession session = findSession(sessionId);
        if (session.getStatus() != GameSession.Status.ACTIVE)
            throw new IllegalStateException("No active question");

        List<Question> questions = session.getQuiz().getQuestions();
        int idx = session.getCurrentQuestionIndex();
        if (idx >= questions.size())
            throw new IllegalStateException("No more questions");

        return QuestionResponse.from(questions.get(idx));
    }

    public AnswerResultResponse submitAnswer(String sessionId, SubmitAnswerRequest req) {
        GameSession session = findSession(sessionId);
        if (session.getStatus() != GameSession.Status.ACTIVE)
            throw new IllegalStateException("Game is not active");

        Player player = playerRepository.findById(req.getPlayerId())
                .orElseThrow(() -> new EntityNotFoundException("Player not found"));

        Answer answer = answerRepository.findById(req.getAnswerId())
                .orElseThrow(() -> new EntityNotFoundException("Answer not found"));

        if (player.isHasAnswered()) {
            throw new IllegalStateException("Player already answered");
        }
        player.setHasAnswered(true);

        boolean correct = answer.isCorrect();
        int pointsEarned = 0;

        if (correct) {
            // Find the question to get the points value
            List<Question> questions = session.getQuiz().getQuestions();
            Question currentQuestion = questions.stream()
                    .filter(q -> q.getId().equals(req.getQuestionId()))
                    .findFirst()
                    .orElseThrow(() -> new EntityNotFoundException("Question not found"));

            int basePoints = currentQuestion.getPoints();
            int timeLimit = currentQuestion.getTimeLimit();
            int timeTaken = req.getTimeTaken() != null ? req.getTimeTaken() : timeLimit;
            int otherPlayers = session.getPlayers().size() - 1;

            if (otherPlayers == 0) {
                // If you are the only one, you just get the question points
                pointsEarned = basePoints;
            } else {
                // The quicker you are the more bonus you get
                double speedRatio = Math.max(0, (double) (timeLimit - timeTaken) / timeLimit);
                pointsEarned = basePoints + (int)(basePoints * speedRatio);
            }
        }

        // Defer score application until round close (all players answered).
        player.setPendingPoints(pointsEarned);
        playerRepository.save(player);
        return new AnswerResultResponse(correct, pointsEarned);
    }

    @Transactional(readOnly = true)
    public boolean checkAllPlayersAnswered(String sessionId) {
        GameSession session = findSession(sessionId);
        if (session.getPlayers().isEmpty()) return false;
        return session.getPlayers().stream().allMatch(Player::isHasAnswered);
    }

    public SessionResponse nextQuestion(String sessionId, User requester) {
        GameSession session = findSession(sessionId);
        assertHost(session, requester);

        int nextIdx = session.getCurrentQuestionIndex() + 1;
        int totalQuestions = session.getQuiz().getQuestions().size();

        if (nextIdx >= totalQuestions) {
            // Flush any pending points before finalizing the game.
            applyPendingPoints(session);
            session.setStatus(GameSession.Status.FINISHED);
        } else {
            session.setCurrentQuestionIndex(nextIdx);
            session.setStatus(GameSession.Status.ACTIVE);
            session.getPlayers().forEach(p -> {
                p.setHasAnswered(false);
                p.setPendingPoints(0);
            });
        }

        return SessionResponse.from(sessionRepository.save(session));
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse getLeaderboard(String sessionId) {
        GameSession session = findSession(sessionId);
        List<PlayerResponse> sorted = session.getPlayers().stream()
                .sorted(Comparator.comparingInt(Player::getScore).reversed())
                .map(PlayerResponse::from)
                .toList();

        return new LeaderboardResponse(sessionId, false, sorted);
    }

    @Transactional(readOnly = true)
    public LeaderboardResponse getResults(String sessionId) {
        GameSession session = findSession(sessionId);
        List<PlayerResponse> sorted = session.getPlayers().stream()
                .sorted(Comparator.comparingInt(Player::getScore).reversed())
                .map(PlayerResponse::from)
                .toList();

        return new LeaderboardResponse(sessionId, true, sorted);
    }

    public void finalizeRoundScores(String sessionId) {
        GameSession session = findSession(sessionId);
        applyPendingPoints(session);
        playerRepository.saveAll(session.getPlayers());
    }

    /* ---- helpers ---- */

    private void applyPendingPoints(GameSession session) {
        session.getPlayers().forEach(p -> {
            int pending = p.getPendingPoints();
            if (pending > 0) {
                p.setScore(p.getScore() + pending);
            }
            p.setPendingPoints(0);
        });
    }

    private GameSession findSession(String id) {
        return sessionRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Session not found: " + id));
    }

    private void assertHost(GameSession session, User user) {
        if (!session.getHost().getId().equals(user.getId()))
            throw new SecurityException("Only the host can perform this action");
    }

    private String generatePin() {
        String pin;
        do {
            pin = String.format("%06d", random.nextInt(1_000_000));
        } while (sessionRepository.findByGamePin(pin).isPresent());
        return pin;
    }
}
