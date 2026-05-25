package com.marvin.onboarding.util;

import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

@Component
public class ParagraphSplitter {

    public List<String> split(String content) {
        return Arrays.stream(content.split("\\r?\\n\\s*\\r?\\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
