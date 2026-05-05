package com.quizblitz.dto.request;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.List;

@Data
public class CreateQuizRequest {
    @NotBlank private String title;
    private String description;
    private String coverImageUrl;
    private boolean isPublic;
    @NotEmpty private List<QuestionRequest> questions;

    @Data
    public static class QuestionRequest {
        @NotBlank private String text;
        private String imageUrl;
        private int timeLimit;
        private int points;
        @NotEmpty private List<AnswerRequest> answers;
    }

    @Data
    public static class AnswerRequest {
        @NotBlank private String text;
        private boolean isCorrect;
        private String color;
    }
}
