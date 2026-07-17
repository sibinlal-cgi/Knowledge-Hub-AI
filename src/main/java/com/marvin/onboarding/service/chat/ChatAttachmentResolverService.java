package com.marvin.onboarding.service.chat;

import com.marvin.onboarding.entity.DocumentImage;
import com.marvin.onboarding.model.AttachmentDto;
import com.marvin.onboarding.model.RetrievedChunk;
import com.marvin.onboarding.repository.DocumentImageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Service to resolve visual attachments and source documents for conversational RAG chats.
 * Aligns extractions deterministically with cited document filenames parsed from the LLM response.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class ChatAttachmentResolverService {

    private final DocumentImageRepository documentImageRepository;

    /**
     * Extracts and returns image attachment metadata from accepted chunks, filtering by the cited sources in the LLM answer.
     */
    public List<AttachmentDto> resolveAttachments(List<RetrievedChunk> acceptedChunks, String answer) {
        Set<String> citedSources = parseCitedSources(answer);
        boolean hasCitations = !citedSources.isEmpty();
        boolean hasSourceTag = answer.toLowerCase().contains("[source:");
        log.info("DEBUG-TRACE: Parsed cited sources from LLM answer: hasCitations={}, citedSources={}", hasCitations, citedSources);

        List<UUID> imageIds = new ArrayList<>();
        Pattern markerPattern = Pattern.compile("\\[IMG_LOC_ID:([a-fA-F0-9\\-]{36})\\]");

        for (RetrievedChunk chunk : acceptedChunks) {
            // If LLM cited specific sources, only extract images from those cited sources.
            // If LLM explicitly cited [source: none], do not attach any images.
            // If LLM completely failed to output a [source: ...] tag, fallback to all accepted chunks.
            if (hasCitations) {
                if (!isSourceCited(chunk.getDocumentName(), citedSources)) {
                    continue;
                }
            } else if (hasSourceTag) {
                continue; // Explicit [source: none] -> skip attaching images
            }

            if (chunk.getContent() != null) {
                Matcher matcher = markerPattern.matcher(chunk.getContent());
                while (matcher.find()) {
                    try {
                        UUID imgId = UUID.fromString(matcher.group(1));
                        if (!imageIds.contains(imgId)) {
                            imageIds.add(imgId);
                        }
                    } catch (IllegalArgumentException e) {
                        // ignore invalid UUID formats
                    }
                }
            }
        }

        log.info("DEBUG-TRACE: Extracted image IDs from accepted chunks: count = {}, IDs = {}", 
                imageIds.size(), imageIds);

        List<AttachmentDto> attachments = new ArrayList<>();
        if (!imageIds.isEmpty()) {
            List<DocumentImage> matchedImages = documentImageRepository.findAllById(imageIds);
            log.info("DEBUG-TRACE: DocumentImage metadata records loaded: count = {}", matchedImages.size());

            Map<UUID, DocumentImage> imageMap = matchedImages.stream()
                    .collect(Collectors.toMap(DocumentImage::getId, img -> img));

            for (UUID imgId : imageIds) {
                DocumentImage img = imageMap.get(imgId);
                if (img != null) {
                    log.info("DEBUG-TRACE: Mapping image ID {} | Match found", imgId);
                    attachments.add(AttachmentDto.builder()
                            .id(img.getId())
                            .type("IMAGE")
                            .title(img.getDocumentName() + " - Page " + (img.getPageNumber() > 0 ? img.getPageNumber() : "Inline"))
                            .url("/api/images/" + img.getId())
                            .mimeType(img.getMimeType())
                            .sourceDocument(img.getDocumentName())
                            .pageNumber(img.getPageNumber())
                            .build());
                }
            }
        }
        return attachments;
    }

    /**
     * Resolves the final document sources to list based on what was actually cited by the LLM.
     */
    public List<String> resolveSources(List<RetrievedChunk> acceptedChunks, String answer) {
        Set<String> citedSources = parseCitedSources(answer);
        boolean hasCitations = !citedSources.isEmpty();
        boolean hasSourceTag = answer.toLowerCase().contains("[source:");

        if (hasCitations) {
            return acceptedChunks.stream()
                    .map(RetrievedChunk::getDocumentName)
                    .filter(Objects::nonNull)
                    .filter(docName -> isSourceCited(docName, citedSources))
                    .distinct()
                    .collect(Collectors.toList());
        } else if (hasSourceTag) {
            return Collections.emptyList();
        } else {
            return acceptedChunks.stream()
                    .map(RetrievedChunk::getDocumentName)
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
        }
    }

    /**
     * Parses cited document filenames out of the LLM response block: [source: file1.docx, file2.docx]
     */
    public Set<String> parseCitedSources(String answer) {
        if (answer == null) {
            return Collections.emptySet();
        }
        Set<String> citedSources = new HashSet<>();
        Pattern sourcePattern = Pattern.compile("\\[source:\\s*(.*?)\\]", Pattern.CASE_INSENSITIVE);
        Matcher sourceMatcher = sourcePattern.matcher(answer);
        while (sourceMatcher.find()) {
            String sourcesList = sourceMatcher.group(1);
            if (sourcesList != null && !sourcesList.trim().equalsIgnoreCase("none")) {
                String[] parts = sourcesList.split(",");
                for (String part : parts) {
                    String trimmed = part.trim().toLowerCase();
                    if (!trimmed.isEmpty()) {
                        citedSources.add(trimmed);
                    }
                }
            }
        }
        return citedSources;
    }

    /**
     * Checks if a document name matches any of the cited sources (case-insensitive, extension-relaxed, or substring-matching).
     */
    public boolean isSourceCited(String docName, Set<String> citedSources) {
        if (docName == null || citedSources == null || citedSources.isEmpty()) {
            return false;
        }
        String normalizedDoc = docName.trim().toLowerCase();
        
        // Base name without extension (e.g., "images" for "images.docx")
        String docBase = normalizedDoc;
        if (normalizedDoc.contains(".")) {
            docBase = normalizedDoc.substring(0, normalizedDoc.lastIndexOf('.'));
        }

        for (String cited : citedSources) {
            String normalizedCited = cited.trim().toLowerCase();
            if (normalizedCited.isEmpty()) {
                continue;
            }

            // Base name of cited source (e.g., "images" if they cited "images.docx")
            String citedBase = normalizedCited;
            if (normalizedCited.contains(".")) {
                citedBase = normalizedCited.substring(0, normalizedCited.lastIndexOf('.'));
            }

            // Perform direct comparison, base name comparison, or containment checks
            if (normalizedDoc.equals(normalizedCited) || 
                docBase.equals(citedBase) ||
                normalizedDoc.contains(normalizedCited) ||
                normalizedCited.contains(normalizedDoc)) {
                return true;
            }
        }
        return false;
    }
}
