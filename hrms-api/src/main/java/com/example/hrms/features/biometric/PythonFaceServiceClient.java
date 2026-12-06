package com.example.hrms.features.biometric;

import com.example.hrms.common.exception.AppException;
import com.example.hrms.common.exception.ErrorCode;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;

/**
 * HTTP client for the internal Python Face Service (M5.2).
 * Never logs raw images, embeddings, or API keys.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PythonFaceServiceClient {

    private final RestClient pythonFaceRestClient;
    private final PythonFaceServiceConfig config;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public boolean isConfigured() {
        return config.getFaceServiceUrl() != null && !config.getFaceServiceUrl().isBlank();
    }

    public boolean isHealthy() {
        if (!isConfigured()) {
            return false;
        }
        try {
            HealthResponse res = pythonFaceRestClient.get()
                    .uri(baseUrl() + "/internal/v1/health")
                    .retrieve()
                    .body(HealthResponse.class);
            return res != null && "UP".equalsIgnoreCase(res.status()) && res.modelLoaded();
        } catch (Exception e) {
            log.warn("Python face service health check failed: {}", e.getMessage());
            return false;
        }
    }

    public EnrollResponse enrollImage(
            byte[] imageBytes,
            String mimeType,
            String filename,
            boolean requireLiveness,
            String requestId) {
        ensureConfigured();
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        ByteArrayResource resource = new ByteArrayResource(imageBytes) {
            @Override
            public String getFilename() {
                return filename != null && !filename.isBlank() ? filename : "face.jpg";
            }
        };
        HttpHeaders partHeaders = new HttpHeaders();
        partHeaders.setContentType(MediaType.parseMediaType(
                mimeType != null && !mimeType.isBlank() ? mimeType : MediaType.IMAGE_JPEG_VALUE));
        body.add("image", new HttpEntity<>(resource, partHeaders));
        body.add("require_liveness", Boolean.toString(requireLiveness));
        if (requestId != null && !requestId.isBlank()) {
            body.add("request_id", requestId);
        }

        try {
            EnrollResponse res = pythonFaceRestClient.post()
                    .uri(baseUrl() + "/internal/v1/face/enroll")
                    .header("X-API-Key", config.getFaceServiceApiKey())
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(EnrollResponse.class);
            if (res == null) {
                throw new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
            }
            return res;
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            throw mapRemoteError(e.getResponseBodyAsString(), e.getStatusCode().value());
        } catch (ResourceAccessException e) {
            log.warn("Python face service unreachable during enroll: {}", e.getMessage());
            throw new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
        }
    }

    public VerifyResponse verifyImage(
            byte[] probeImageBytes,
            String mimeType,
            float[] referenceEmbedding,
            String expectedModelVersion,
            boolean requireLiveness,
            String requestId) {
        ensureConfigured();
        List<Float> refList = new java.util.ArrayList<>(referenceEmbedding.length);
        for (float v : referenceEmbedding) {
            refList.add(v);
        }
        VerifyRequest payload = new VerifyRequest(
                Base64.getEncoder().encodeToString(probeImageBytes),
                mimeType != null && !mimeType.isBlank() ? mimeType : MediaType.IMAGE_JPEG_VALUE,
                refList,
                expectedModelVersion,
                requireLiveness,
                requestId);

        try {
            VerifyResponse res = pythonFaceRestClient.post()
                    .uri(baseUrl() + "/internal/v1/face/verify")
                    .header("X-API-Key", config.getFaceServiceApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(VerifyResponse.class);
            if (res == null) {
                throw new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
            }
            return res;
        } catch (HttpClientErrorException | HttpServerErrorException e) {
            throw mapRemoteError(e.getResponseBodyAsString(), e.getStatusCode().value());
        } catch (ResourceAccessException e) {
            log.warn("Python face service unreachable during verify: {}", e.getMessage());
            throw new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
        }
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new AppException(ErrorCode.FACE_NOT_IMPLEMENTED);
        }
    }

    private String baseUrl() {
        String url = config.getFaceServiceUrl().trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private AppException mapRemoteError(String body, int httpStatus) {
        String errorCode = null;
        try {
            if (body != null && !body.isBlank()) {
                JsonNode root = objectMapper.readTree(body);
                errorCode = root.path("detail").path("error_code").asText(null);
            }
        } catch (Exception ignored) {
        }
        if (errorCode == null) {
            return httpStatus >= 500
                    ? new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE)
                    : new AppException(ErrorCode.FACE_IMAGE_INVALID);
        }
        return switch (errorCode) {
            case "IMAGE_TOO_LARGE" -> new AppException(ErrorCode.FACE_IMAGE_TOO_LARGE);
            case "INVALID_IMAGE" -> new AppException(ErrorCode.FACE_IMAGE_INVALID);
            case "FACE_NOT_DETECTED" -> new AppException(ErrorCode.FACE_NOT_DETECTED);
            case "MULTIPLE_FACES" -> new AppException(ErrorCode.MULTIPLE_FACES);
            case "FACE_QUALITY_FAILED" -> new AppException(ErrorCode.FACE_QUALITY_FAILED);
            case "LIVENESS_FAILED" -> new AppException(ErrorCode.LIVENESS_FAILED);
            case "LIVENESS_NOT_IMPLEMENTED" -> new AppException(ErrorCode.FACE_NOT_IMPLEMENTED);
            case "MODEL_VERSION_MISMATCH" -> new AppException(ErrorCode.MODEL_VERSION_MISMATCH);
            case "EMBEDDING_INVALID" -> new AppException(ErrorCode.BIOMETRIC_EMBEDDING_INVALID);
            case "MODEL_NOT_LOADED", "INVALID_API_KEY", "RATE_LIMITED" ->
                new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
            default -> new AppException(ErrorCode.FACE_SERVICE_UNAVAILABLE);
        };
    }

    public record HealthResponse(
            String status,
            @JsonProperty("model_loaded") boolean modelLoaded,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("device_type") String deviceType,
            @JsonProperty("service_version") String serviceVersion) {
    }

    public record QualityResult(
            boolean passed,
            @JsonProperty("face_count") int faceCount,
            String reason) {
    }

    public record LivenessResult(
            String status,
            boolean passed,
            String detail) {
    }

    public record EnrollResponse(
            boolean success,
            List<Float> embedding,
            @JsonProperty("embedding_dimension") Integer embeddingDimension,
            @JsonProperty("model_name") String modelName,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("preprocessing_version") String preprocessingVersion,
            @JsonProperty("quality_result") QualityResult qualityResult,
            @JsonProperty("liveness_result") LivenessResult livenessResult,
            @JsonProperty("processing_time_ms") double processingTimeMs,
            @JsonProperty("failure_reason") String failureReason) {
    }

    public record VerifyRequest(
            @JsonProperty("probe_image_base64") String probeImageBase64,
            @JsonProperty("probe_mime_type") String probeMimeType,
            @JsonProperty("reference_embedding") List<Float> referenceEmbedding,
            @JsonProperty("expected_model_version") String expectedModelVersion,
            @JsonProperty("require_liveness") boolean requireLiveness,
            @JsonProperty("request_id") String requestId) {
    }

    public record VerifyResponse(
            @JsonProperty("face_detected") boolean faceDetected,
            @JsonProperty("quality_passed") boolean qualityPassed,
            @JsonProperty("liveness_passed") boolean livenessPassed,
            @JsonProperty("liveness_status") String livenessStatus,
            @JsonProperty("match_result") boolean matchResult,
            @JsonProperty("similarity_score") Float similarityScore,
            @JsonProperty("threshold_version") String thresholdVersion,
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("processing_time_ms") double processingTimeMs,
            @JsonProperty("failure_reason") String failureReason) {
    }
}
