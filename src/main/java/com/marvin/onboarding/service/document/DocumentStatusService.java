package com.marvin.onboarding.service.document;

import com.marvin.onboarding.repository.DocumentMetadataRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@AllArgsConstructor
public class DocumentStatusService {

    private final DocumentMetadataRepository documentMetadataRepository;

    @Transactional
    public void updateDocumentStatus(String id, String status) {
        documentMetadataRepository.updateStatus(id, status);
    }



}
