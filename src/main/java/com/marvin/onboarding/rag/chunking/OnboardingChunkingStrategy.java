package com.marvin.onboarding.rag.chunking;
import com.marvin.onboarding.constants.Constants;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.util.ParagraphSplitter;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Slf4j
public class OnboardingChunkingStrategy implements IChunkingStrategy {

    private final ParagraphSplitter paragraphSplitter;
    private final DocumentSplitter recursiveDocSplitter = DocumentSplitters
            .recursive(500, 50);

    @Override
    public List<TextChunk> getChunks(SourceDocument document) {

        List<TextChunk> finalChunks = new ArrayList<>();
        int index = 0;

        List<String> sections = splitByHeadings(document.content());
        for (String section : sections) {
            String heading = extractHeading(section);
            List<String> paragraphs = paragraphSplitter.split(section);
            for (String para : paragraphs) {
                index = processParagraph(document, para, finalChunks, index);
            }
        }

        return finalChunks;
    }

    private String extractHeading(String section) {
        String[] lines = section.split("\n", 2);
        if (lines.length > 0 && lines[0].startsWith(Constants.HEADING_STARTER)) {
            return lines[0].replace(Constants.HEADING_STARTER, "").trim();
        }
        return "General";
    }

    private int processParagraph(SourceDocument document,
                                 String text,
                                 List<TextChunk> chunks,
                                 int index) {

        if (text.length() <= 500) {
            TextSegment segment = TextSegment.from(text);
            chunks.add(createChunk(document, text, segment, index++));
        } else {
            Document lcDoc = Document.from(text);
            List<TextSegment> segments = recursiveDocSplitter.split(lcDoc);

            for (TextSegment segment : segments) {
                chunks.add(createChunk(document, segment.text(), segment, index++));
            }
        }
        return index;
    }

    private List<String> splitByHeadings(String content) {
        return Arrays.stream(content.split("(?=" + Constants.HEADING_STARTER + ")"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private TextChunk createChunk(SourceDocument document, String text, TextSegment segment, int index) {
        return new TextChunk(
                UUID.randomUUID(),
                document.documentId(),
                index,
                text,
                document.version()
        );
    }
}
