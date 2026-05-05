package com.quizblitz.dto.response;

import com.quizblitz.entity.Player;
import lombok.Data;

@Data
public class PlayerResponse {
    private String id;
    private String nickname;
    private String avatarUrl;
    private int score;
    private boolean anonymous;

    public static PlayerResponse from(Player p) {
        var r = new PlayerResponse();
        r.id = p.getId();
        r.nickname = p.getNickname();
        r.avatarUrl = p.getAvatarUrl();
        r.score = p.getScore();
        r.anonymous = p.isAnonymous();
        return r;
    }
}
