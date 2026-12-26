package com.allstudy.api.controller;

import com.allstudy.api.dto.AdminSenseItemResponse;
import com.allstudy.api.dto.MediaUploadResponse;
import com.allstudy.api.service.AdminMediaService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/senses")
@RequiredArgsConstructor
public class AdminMediaController {

    private final AdminMediaService adminMediaService;

    /** 예: GET /api/admin/senses?hasMedia=false&topic=travel&limit=50 */
    @GetMapping
    public ResponseEntity<List<AdminSenseItemResponse>> listSenses(
            @RequestParam(required = false) Boolean hasMedia,
            @RequestParam(required = false) String topic,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(adminMediaService.listSenses(hasMedia, topic, limit));
    }

    /** 예: POST /api/admin/senses/12/media (multipart/form-data) */
    @PostMapping(value = "/{senseId}/media", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MediaUploadResponse> uploadMedia(
            @PathVariable Long senseId,
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "poster", required = false) MultipartFile poster,
            @RequestParam(required = false) String altText,
            @RequestParam(required = false) String aiPrompt,
            @RequestParam(required = false) Integer durationMs,
            @RequestParam(defaultValue = "AI_GENERATED") String sourceCode,
            @RequestParam(defaultValue = "true") boolean setPrimary) {
        MediaUploadResponse result = adminMediaService.uploadSenseMedia(
                senseId, file, poster, altText, aiPrompt, durationMs, sourceCode, setPrimary
        );
        return ResponseEntity.ok(result);
    }

    /** 예: DELETE /api/admin/senses/12/media/5 */
    @DeleteMapping("/{senseId}/media/{mediaId}")
    public ResponseEntity<Void> unlinkMedia(
            @PathVariable Long senseId,
            @PathVariable Long mediaId) {
        adminMediaService.unlinkMedia(senseId, mediaId);
        return ResponseEntity.noContent().build();
    }
}