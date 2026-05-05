package com.quizblitz.repository;

import com.quizblitz.entity.Player;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface PlayerRepository extends JpaRepository<Player, String> {
    List<Player> findByUserId(String userId);
    long countByUserId(String userId);
}
