package com.example.authapi.process.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProcessRequest(
        @NotBlank @Size(max = 10_000) String text
) { }
