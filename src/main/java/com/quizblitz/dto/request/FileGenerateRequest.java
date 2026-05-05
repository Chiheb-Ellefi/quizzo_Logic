package com.quizblitz.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class FileGenerateRequest {
    @NotBlank private String fileUrl;
    @Min(1) @Max(20) private int questionCount = 10;
}
