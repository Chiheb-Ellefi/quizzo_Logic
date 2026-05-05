package com.quizblitz.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AnonymousJoinRequest {
    @NotBlank private String pin;
    @NotBlank private String nickname;
    private String avatarUrl;
}
