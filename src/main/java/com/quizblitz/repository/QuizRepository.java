package com.quizblitz.repository;

import com.quizblitz.entity.Quiz;
import com.quizblitz.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface QuizRepository extends JpaRepository<Quiz, String> {
    List<Quiz> findByIsPublicTrue();
    List<Quiz> findByAuthor(User author);
    long countByAuthor(User author);
}
