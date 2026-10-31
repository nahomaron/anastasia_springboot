package com.anastasia.Anastasia_BackEnd.common.aws;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;

@Service
@Profile({"dev", "staging", "prod"})
@RequiredArgsConstructor
public class AwsS3Service implements S3Service {

    @Value("${aws.s3.bucket}")
    private String bucketName;

    @Value("${aws.s3.prefix:}")
    private String bucketPrefix;

    @Value("${aws.s3.download-url-ttl:PT5M}")
    private Duration downloadUrlTtl;

    private final S3Presigner presigner;
    private final S3Client s3Client;

    @Override
    public PresignedUrlResponse generatePresignedUploadUrl(String objectKey, String contentType) {
        String storageKey = prefixedKey(objectKey);
        PutObjectRequest objectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(storageKey)
                .contentType(contentType)
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(Duration.ofMinutes(5))
                .putObjectRequest(objectRequest)
                .build();

        PresignedPutObjectRequest presignedRequest = presigner.presignPutObject(presignRequest);

        return new PresignedUrlResponse(null, objectKey, null, presignedRequest.url().toString(), contentType);
    }

    @Override
    public String generatePresignedDownloadUrl(String objectKey) {
        GetObjectRequest objectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(prefixedKey(objectKey))
                .responseContentDisposition("inline")
                .build();
        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(downloadUrlTtl)
                .getObjectRequest(objectRequest)
                .build();
        return presigner.presignGetObject(presignRequest).url().toString();
    }

    @Override
    public StoredObjectMetadata verifyUploadedObject(String objectKey) {
        HeadObjectResponse response = s3Client.headObject(HeadObjectRequest.builder()
                .bucket(bucketName)
                .key(prefixedKey(objectKey))
                .build());
        return new StoredObjectMetadata(
                objectKey,
                response.contentType(),
                response.contentLength()
        );
    }

    private String prefixedKey(String objectKey) {
        if (bucketPrefix == null || bucketPrefix.isBlank()) {
            return objectKey;
        }
        String normalizedPrefix = bucketPrefix.trim().replaceAll("^/+", "").replaceAll("/+$", "");
        return normalizedPrefix + "/" + objectKey;
    }
}
