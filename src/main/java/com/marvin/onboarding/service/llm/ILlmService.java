package com.marvin.onboarding.service.llm;

public interface ILlmService {

    LlmResponse generate(LlmRequest request);
}
