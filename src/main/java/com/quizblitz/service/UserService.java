package com.quizblitz.service;

import com.quizblitz.dto.request.UpdateProfileRequest;
import com.quizblitz.dto.response.UserResponse;
import com.quizblitz.entity.Player;
import com.quizblitz.entity.User;
import com.quizblitz.repository.PlayerRepository;
import com.quizblitz.repository.QuizRepository;
import com.quizblitz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository userRepository;
    private final QuizRepository quizRepository;
    private final PlayerRepository playerRepository;

    @Transactional(readOnly = true)
    public UserResponse getProfile(User user) {
        long quizzesCreated = quizRepository.countByAuthor(user);
        long gamesPlayed    = playerRepository.countByUserId(user.getId());
        Integer bestRank    = computeBestRank(user.getId());
        return UserResponse.from(user, quizzesCreated, gamesPlayed, bestRank);
    }

    public UserResponse updateProfile(User user, UpdateProfileRequest req) {
        if (req.getUsername() != null && !req.getUsername().isBlank()) {
            if (!req.getUsername().equals(user.getDisplayName()) &&
                userRepository.existsByUsername(req.getUsername())) {
                throw new IllegalArgumentException("Username already taken");
            }
            user.setUsername(req.getUsername());
        }
        if (req.getAvatarUrl() != null) {
            user.setAvatarUrl(req.getAvatarUrl());
        }
        User saved = userRepository.save(user);
        long quizzesCreated = quizRepository.countByAuthor(saved);
        long gamesPlayed    = playerRepository.countByUserId(saved.getId());
        Integer bestRank    = computeBestRank(saved.getId());
        return UserResponse.from(saved, quizzesCreated, gamesPlayed, bestRank);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /**
     * For each session the user participated in, find their rank (1-based,
     * sorted by score descending). Returns the best (lowest) rank, or null
     * if the user has never played.
     */
    private Integer computeBestRank(String userId) {
        List<Player> myPlayers = playerRepository.findByUserId(userId);
        if (myPlayers.isEmpty()) return null;

        int best = Integer.MAX_VALUE;
        for (Player me : myPlayers) {
            List<Player> sessionPlayers = me.getSession().getPlayers()
                    .stream()
                    .sorted(Comparator.comparingInt(Player::getScore).reversed())
                    .toList();

            AtomicInteger rank = new AtomicInteger(1);
            for (Player p : sessionPlayers) {
                if (p.getId().equals(me.getId())) break;
                rank.incrementAndGet();
            }
            best = Math.min(best, rank.get());
        }
        return best == Integer.MAX_VALUE ? null : best;
    }
}
