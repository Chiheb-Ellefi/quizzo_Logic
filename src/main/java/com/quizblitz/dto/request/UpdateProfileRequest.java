package com.quizblitz.dto.request;
import lombok.Data;

@Data
public class UpdateProfileRequest {
    private String username;
    private String avatarUrl;
}
