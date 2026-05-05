package com.quizblitz.dto.response;
import com.quizblitz.entity.Question;
import lombok.Data;
import java.util.List;

@Data
public class QuestionResponse {
    private String id;
    private String text;
    private String imageUrl;
    private int timeLimit;
    private int points;
    private List<AnswerResponse> answers;

    public static QuestionResponse from(Question q) {
        var r = new QuestionResponse();
        r.id = q.getId(); r.text = q.getText();
        r.imageUrl = q.getImageUrl(); r.timeLimit = q.getTimeLimit();
        r.points = q.getPoints();
        r.answers = q.getAnswers().stream().map(AnswerResponse::from).toList();
        return r;
    }
}
