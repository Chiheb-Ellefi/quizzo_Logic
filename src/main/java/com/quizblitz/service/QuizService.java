package com.quizblitz.service;

import com.quizblitz.dto.request.CreateQuizRequest;
import com.quizblitz.dto.response.QuizResponse;
import com.quizblitz.entity.*;
import com.quizblitz.repository.QuizRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class QuizService {

    private final QuizRepository quizRepository;

    @Transactional(readOnly = true)
    public List<QuizResponse> listPublic() {
        return quizRepository.findByIsPublicTrue().stream()
                .map(QuizResponse::fromList)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<QuizResponse> listMine(User user) {
        return quizRepository.findByAuthor(user).stream()
                .map(QuizResponse::fromList)
                .toList();
    }

    @Transactional(readOnly = true)
    public QuizResponse getById(String id) {
        return QuizResponse.fromDetail(findOrThrow(id));
    }

    public QuizResponse create(CreateQuizRequest req, User author) {
        Quiz quiz = Quiz.builder()
                .title(req.getTitle())
                .description(req.getDescription())
                .coverImageUrl(req.getCoverImageUrl())
                .isPublic(req.isPublic())
                .author(author)
                .build();

        req.getQuestions().forEach(qr -> {
            Question question = Question.builder()
                    .text(qr.getText())
                    .imageUrl(qr.getImageUrl())
                    .timeLimit(qr.getTimeLimit())
                    .points(qr.getPoints())
                    .quiz(quiz)
                    .build();

            qr.getAnswers().forEach(ar -> {
                Answer answer = Answer.builder()
                        .text(ar.getText())
                        .correct(ar.isCorrect())
                        .color(ar.getColor())
                        .question(question)
                        .build();
                question.getAnswers().add(answer);
            });

            quiz.getQuestions().add(question);
        });

        return QuizResponse.fromDetail(quizRepository.save(quiz));
    }

    public QuizResponse update(String id, CreateQuizRequest req, User requester) {
        Quiz quiz = findOrThrow(id);
        assertOwner(quiz, requester);

        quiz.setTitle(req.getTitle());
        quiz.setDescription(req.getDescription());
        quiz.setCoverImageUrl(req.getCoverImageUrl());
        quiz.setPublic(req.isPublic());

        quiz.getQuestions().clear();
        req.getQuestions().forEach(qr -> {
            Question question = Question.builder()
                    .text(qr.getText())
                    .imageUrl(qr.getImageUrl())
                    .timeLimit(qr.getTimeLimit())
                    .points(qr.getPoints())
                    .quiz(quiz)
                    .build();

            qr.getAnswers().forEach(ar -> {
                Answer answer = Answer.builder()
                        .text(ar.getText())
                        .correct(ar.isCorrect())
                        .color(ar.getColor())
                        .question(question)
                        .build();
                question.getAnswers().add(answer);
            });

            quiz.getQuestions().add(question);
        });

        return QuizResponse.fromDetail(quizRepository.save(quiz));
    }

    public void delete(String id, User requester) {
        Quiz quiz = findOrThrow(id);
        assertOwner(quiz, requester);
        quizRepository.delete(quiz);
    }

    public Quiz findOrThrow(String id) {
        return quizRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Quiz not found: " + id));
    }

    private void assertOwner(Quiz quiz, User user) {
        if (!quiz.getAuthor().getId().equals(user.getId()))
            throw new SecurityException("Not the quiz owner");
    }
}
