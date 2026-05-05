package com.quizblitz.service;

import com.quizblitz.dto.request.AnonymousJoinRequest;
import com.quizblitz.dto.response.AnonymousJoinResponse;
import com.quizblitz.entity.GameSession;
import com.quizblitz.entity.Player;
import com.quizblitz.repository.GameSessionRepository;
import com.quizblitz.repository.PlayerRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AnonymousGameService {

    private final GameSessionRepository sessionRepository;
    private final PlayerRepository playerRepository;

    public AnonymousJoinResponse joinAnonymous(AnonymousJoinRequest req) {
        GameSession session = sessionRepository.findByGamePin(req.getPin())
                .orElseThrow(() -> new EntityNotFoundException(
                        "No game found with PIN: " + req.getPin()));

        if (session.getStatus() != GameSession.Status.LOBBY) {
            throw new IllegalStateException("Game has already started — cannot join now");
        }

        Player player = Player.builder()
                .nickname(req.getNickname())
                .avatarUrl(req.getAvatarUrl())
                .anonymous(true)
                .session(session)
                .build();

        player = playerRepository.save(player);

        var playerDto = new AnonymousJoinResponse.AnonymousPlayerDto(
                player.getId(),
                player.getNickname(),
                player.getAvatarUrl(),
                player.getScore()
        );

        return new AnonymousJoinResponse(
                session.getId(),
                session.getQuiz().getId(),
                playerDto,
                "Successfully joined the lobby."
        );
    }
}
