package com.quizblitz.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "players")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Player {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(nullable = false)
    private String nickname;

    private String avatarUrl;

    /** Non-null for registered players — links to the User.id */
    @Column(name = "user_id")
    private String userId;

    /** true = joined without a registered account */
    @Builder.Default
    private boolean anonymous = false;

    @Builder.Default
    private boolean hasAnswered = false;

    @Builder.Default
    private int score = 0;

    @Builder.Default
    private int pendingPoints = 0;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private GameSession session;
}
