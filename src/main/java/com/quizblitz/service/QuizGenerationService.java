package com.quizblitz.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizblitz.dto.request.AiGenerateRequest;
import com.quizblitz.dto.request.CreateQuizRequest;
import com.quizblitz.dto.request.FileGenerateRequest;
import com.quizblitz.dto.response.QuizResponse;
import com.quizblitz.entity.User;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Generates quizzes by delegating to the Python RAG script (rag/quiz_gen.py).
 *
 * The Spring server NEVER makes HTTP calls to the Python process.
 * It launches the script as a subprocess, passes arguments via CLI flags,
 * reads JSON from stdout, and the script exits when done.
 *
 * Invocation modes:
 *   python quiz_gen.py --mode prompt  --prompt "<text>" --count 5  --key <GEMINI_KEY>
 *   python quiz_gen.py --mode pdf     --url   "<url>"   --count 10 --key <GEMINI_KEY>
 *   python quiz_gen.py --mode pptx    --url   "<url>"   --count 10 --key <GEMINI_KEY>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QuizGenerationService {

    private final QuizService quizService;
    private final ObjectMapper objectMapper;

    @Value("${kaboot.groq.api-key}")
    private String geminiApiKey;

    /** Absolute path to quiz_gen.py — set via env var or application.properties */
    @Value("${rag.python-executable}")
    private String pythonPath;

    @Value("${rag.script-path}")
    private String scriptPath;

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    public QuizResponse generateFromPrompt(AiGenerateRequest req, User author) {
        List<String> cmd = buildBaseCommand();
        cmd.addAll(List.of(
                "--mode",  "prompt",
                "--prompt", req.getPrompt(),
                "--count",  String.valueOf(req.getQuestionCount()),
                "--key",    geminiApiKey
        ));
        CreateQuizRequest quizReq = runScript(cmd);
        return quizService.create(quizReq, author);
    }

    public QuizResponse generateFromPdf(FileGenerateRequest req, User author) {
        List<String> cmd = buildBaseCommand();
        cmd.addAll(List.of(
                "--mode",  "pdf",
                "--url",   req.getFileUrl(),
                "--count", String.valueOf(req.getQuestionCount()),
                "--key",   geminiApiKey
        ));
        CreateQuizRequest quizReq = runScript(cmd);
        return quizService.create(quizReq, author);
    }

    public QuizResponse generateFromPresentation(FileGenerateRequest req, User author) {
        List<String> cmd = buildBaseCommand();
        cmd.addAll(List.of(
                "--mode",  "pptx",
                "--url",   req.getFileUrl(),
                "--count", String.valueOf(req.getQuestionCount()),
                "--key",   geminiApiKey
        ));
        CreateQuizRequest quizReq = runScript(cmd);
        return quizService.create(quizReq, author);
    }

    // -----------------------------------------------------------------------
    // Script runner — fires in the calling thread (already async via @Async
    // if you wrap the controller call, or just runs synchronously here so the
    // HTTP response waits for the result, which is what the client needs).
    // -----------------------------------------------------------------------

    private CreateQuizRequest runScript(List<String> command) {
        log.info("Launching RAG script: {}", String.join(" ", maskKey(command)));
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(false); // keep stderr separate for logging

        try {
            Process process = pb.start();

            // Drain stderr in a separate daemon thread so it never blocks
            Thread stderrReader = new Thread(() -> {
                try (var reader = new BufferedReader(
                        new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
                    reader.lines().forEach(line -> log.debug("[rag] {}", line));
                } catch (IOException ignored) {}
            });
            stderrReader.setDaemon(true);
            stderrReader.start();

            // Read full stdout
            String stdout;
            try (var reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                stdout = reader.lines()
                        .reduce("", (a, b) -> a + b + "\n")
                        .trim();
            }

            boolean finished = process.waitFor(120, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new RuntimeException("RAG script timed out after 120 seconds");
            }

            int exitCode = process.exitValue();
            if (exitCode != 0) {
                throw new RuntimeException("RAG script exited with code " + exitCode);
            }

            if (stdout.isBlank()) {
                throw new RuntimeException("RAG script produced no output");
            }

            log.debug("[rag] stdout: {}", stdout);
            return objectMapper.readValue(stdout, CreateQuizRequest.class);

        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Failed to run RAG script: " + e.getMessage(), e);
        }
    }

    private List<String> buildBaseCommand() {
        return new ArrayList<>(List.of(pythonPath, scriptPath));
    }
    /** Replace the actual key value with *** in log output */
    private List<String> maskKey(List<String> cmd) {
        var masked = new ArrayList<>(cmd);
        int keyIdx = masked.indexOf("--key");
        if (keyIdx >= 0 && keyIdx + 1 < masked.size()) {
            masked.set(keyIdx + 1, "***");
        }
        return masked;
    }
}
