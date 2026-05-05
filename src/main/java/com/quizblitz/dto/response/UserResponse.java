package com.quizblitz.dto.response;
import com.quizblitz.entity.User;
import lombok.Data;

@Data
public class UserResponse {
    private String id;
    private String username;
    private String email;
    private String avatarUrl;
    private long quizzesCreated;
    private long gamesPlayed;
    private Integer bestRank;  // null when the user has never played

    public static UserResponse from(User u) {
        return from(u, 0L, 0L, null);
    }

    public static UserResponse from(User u, long quizzesCreated, long gamesPlayed, Integer bestRank) {
        var r = new UserResponse();
        r.id = u.getId(); r.username = u.getDisplayName();
        r.email = u.getEmail(); r.avatarUrl = u.getAvatarUrl();
        r.quizzesCreated = quizzesCreated;
        r.gamesPlayed = gamesPlayed;
        r.bestRank = bestRank;
        return r;
    }
}
