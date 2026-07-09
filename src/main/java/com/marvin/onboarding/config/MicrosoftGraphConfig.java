package com.marvin.onboarding.config;

import com.azure.identity.ClientSecretCredential;
import com.azure.identity.ClientSecretCredentialBuilder;
import com.microsoft.graph.serviceclient.GraphServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@Slf4j
public class MicrosoftGraphConfig {

    @Value("${sharepoint.tenant-id:dummy-tenant-id}")
    private String tenantId;

    @Value("${sharepoint.client-id:dummy-client-id}")
    private String clientId;

    @Value("${sharepoint.client-secret:dummy-client-secret}")
    private String clientSecret;

    @Bean
    public GraphServiceClient graphServiceClient() {
        log.info("Initializing Microsoft GraphServiceClient for tenant-id: {}", tenantId);
        
        ClientSecretCredential credential = new ClientSecretCredentialBuilder()
                .tenantId(tenantId)
                .clientId(clientId)
                .clientSecret(clientSecret)
                .build();
                
        return new GraphServiceClient(credential);
    }
}
