package com.quizblitz.dto.response;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data @AllArgsConstructor
public class AnswerResultResponse {
    private boolean isCorrect;
    private int pointsEarned;
}
