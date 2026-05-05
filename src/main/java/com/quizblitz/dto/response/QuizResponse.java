package com.quizblitz.dto.response;
import com.quizblitz.entity.Quiz;
import lombok.Data;
import java.time.Instant;
import java.util.List;

@Data
public class QuizResponse {
    private String id;
    private String title;
    private String description;
    private String coverImageUrl;
    private String authorId;
    private String authorName;
    private boolean isPublic;
    private Instant createdAt;
    private int questionCount;
    private List<QuestionResponse> questions; // null in list view

    public static QuizResponse fromList(Quiz q) {
        return map(q, false);
    }

    public static QuizResponse fromDetail(Quiz q) {
        return map(q, true);
    }

    private static QuizResponse map(Quiz q, boolean includeQuestions) {
        var r = new QuizResponse();
        r.id = q.getId(); r.title = q.getTitle();
        r.description = q.getDescription(); r.coverImageUrl = q.getCoverImageUrl();
        r.authorId = q.getAuthor().getId(); r.authorName = q.getAuthor().getDisplayName();
        r.isPublic = q.isPublic(); r.createdAt = q.getCreatedAt();
        r.questionCount = q.getQuestions() != null ? q.getQuestions().size() : 0;
        if (includeQuestions) {
            r.questions = q.getQuestions().stream().map(QuestionResponse::from).toList();
        }
        return r;
    }
}
