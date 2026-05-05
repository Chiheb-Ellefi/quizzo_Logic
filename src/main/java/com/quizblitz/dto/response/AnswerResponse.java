package com.quizblitz.dto.response;
import com.quizblitz.entity.Answer;
import lombok.Data;

@Data
public class AnswerResponse {
    private String id;
    private String text;
    private boolean correct;
    private String color;

    public static AnswerResponse from(Answer a) {
        var r = new AnswerResponse();
        r.id = a.getId(); r.text = a.getText();
        r.correct = a.isCorrect(); r.color = a.getColor();
        return r;
    }
}
