package com.dfs.storage.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * Builds a single S3Client using the default AWS credential provider
 * chain (env vars, ~/.aws/credentials, instance profile, etc.). All
 * configured storage nodes in this sample use one region for
 * simplicity; see README "Multi-region" section for how to extend
 * this to one S3Client per region.
 */
@Configuration
public class AwsS3Config {

    @Value("${aws.region:us-east-1}")
    private String region;

    @Bean
    public S3Client s3Client() {
        return S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create())
                .build();
    }
}
