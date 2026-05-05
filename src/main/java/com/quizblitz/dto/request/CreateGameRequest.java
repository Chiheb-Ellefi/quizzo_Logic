package com.quizblitz.dto.request;
import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class CreateGameRequest {
    @NotBlank private String quizId;
}
