package com.quizblitz.controller;

import com.quizblitz.dto.request.AiGenerateRequest;
import com.quizblitz.dto.request.CreateQuizRequest;
import com.quizblitz.dto.request.FileGenerateRequest;
import com.quizblitz.dto.response.QuizResponse;
import com.quizblitz.entity.User;
import com.quizblitz.service.QuizGenerationService;
import com.quizblitz.service.QuizService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/quizzes")
@RequiredArgsConstructor
public class QuizController {

    private final QuizService quizService;
    private final QuizGenerationService quizGenerationService;

    // ── Standard CRUD ────────────────────────────────────────────────────────

    @GetMapping
    public ResponseEntity<List<QuizResponse>> listPublic() {
        return ResponseEntity.ok(quizService.listPublic());
    }

    @GetMapping("/mine")
    public ResponseEntity<List<QuizResponse>> listMine(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(quizService.listMine(user));
    }

    @GetMapping("/{id}")
    public ResponseEntity<QuizResponse> getById(@PathVariable String id) {
        return ResponseEntity.ok(quizService.getById(id));
    }

    @PostMapping
    public ResponseEntity<QuizResponse> create(@Valid @RequestBody CreateQuizRequest req,
                                               @AuthenticationPrincipal User user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(quizService.create(req, user));
    }

    @PutMapping("/{id}")
    public ResponseEntity<QuizResponse> update(@PathVariable String id,
                                               @Valid @RequestBody CreateQuizRequest req,
                                               @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(quizService.update(id, req, user));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id,
                                       @AuthenticationPrincipal User user) {
        quizService.delete(id, user);
        return ResponseEntity.noContent().build();
    }

    // ── AI / RAG Generation ──────────────────────────────────────────────────

    /**
     * POST /api/quizzes/generate/ai
     * Sends a plain-text prompt to Gemini and returns a saved quiz.
     */
    @PostMapping("/generate/ai")
    public ResponseEntity<QuizResponse> generateFromAi(@Valid @RequestBody AiGenerateRequest req,
                                                        @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(quizGenerationService.generateFromPrompt(req, user));
    }

    /**
     * POST /api/quizzes/generate/pdf
     * Downloads the PDF from Supabase Storage, runs the RAG pipeline, returns a saved quiz.
     */
    @PostMapping("/generate/pdf")
    public ResponseEntity<QuizResponse> generateFromPdf(@Valid @RequestBody FileGenerateRequest req,
                                                         @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(quizGenerationService.generateFromPdf(req, user));
    }

    /**
     * POST /api/quizzes/generate/presentation
     * Downloads the PPTX from Supabase Storage, runs the RAG pipeline, returns a saved quiz.
     */
    @PostMapping("/generate/presentation")
    public ResponseEntity<QuizResponse> generateFromPresentation(@Valid @RequestBody FileGenerateRequest req,
                                                                   @AuthenticationPrincipal User user) {
        return ResponseEntity.ok(quizGenerationService.generateFromPresentation(req, user));
    }
}
