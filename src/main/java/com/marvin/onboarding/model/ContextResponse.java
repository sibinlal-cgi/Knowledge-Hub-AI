package com.marvin.onboarding.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ContextResponse {

    private String prompt;
}
