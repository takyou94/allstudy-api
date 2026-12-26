package com.allstudy.api.dto;

public record MediaUploadResponse(
        Long senseId,
        Long mediaId,
        String mediaType,
        String mimeType,
        String assetUrl,
        String posterUrl,
        Long fileSizeBytes,
        boolean primary
) {}