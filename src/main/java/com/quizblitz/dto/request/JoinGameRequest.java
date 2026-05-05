package com.quizblitz.dto.request;
import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class JoinGameRequest {
    @NotBlank private String pin;
    @NotBlank private String nickname;
}
