package com.quizblitz.dto.request;
import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class SubmitAnswerRequest {
    @NotBlank private String playerId;
    @NotBlank private String questionId;
    @NotBlank private String answerId;
    private Integer timeTaken;
}
