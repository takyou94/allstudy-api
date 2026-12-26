package com.allstudy.api.service;

import com.allstudy.api.dto.AdminSenseItemResponse;
import com.allstudy.api.dto.MediaUploadResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
public class AdminMediaService {

    private static final Map<String, String> MIME_TO_EXT = Map.of(
            "image/png",  "png",
            "image/jpeg", "jpg",
            "image/webp", "webp",
            "image/gif",  "gif",
            "video/mp4",  "mp4",
            "video/webm", "webm"
    );

    private final JdbcClient jdbcClient;
    private final Path storageRoot;
    private final String publicBasePath;

    public AdminMediaService(
            JdbcClient jdbcClient,
            @Value("${app.media.storage-dir:./local-media}") String storageDir,
            @Value("${app.media.public-base-path:/media}") String publicBasePath) {
        this.jdbcClient = jdbcClient;
        this.storageRoot = Paths.get(storageDir).toAbsolutePath().normalize();
        this.publicBasePath = publicBasePath.endsWith("/")
                ? publicBasePath.substring(0, publicBasePath.length() - 1)
                : publicBasePath;
    }

    /** 관리자용 단어(의미) 목록 조회 — hasMedia=false 시 미디어 미등록 단어만 조회 */
    public List<AdminSenseItemResponse> listSenses(Boolean hasMedia, String topicCode, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        String topic = (topicCode == null) ? "" : topicCode.trim().toLowerCase(Locale.ROOT);

        return jdbcClient.sql("""
                SELECT
                    ws.sense_id,
                    l.headword,
                    t.topic_code,
                    ti_ko.name AS topic_name_ko,
                    ws.part_of_speech,
                    ws.definition_origin,
                    s.content  AS example_content,
                    ma.media_id,
                    ma.media_type,
                    ma.asset_url,
                    ma.poster_url,
                    ma.ai_prompt
                FROM allstudy.word_senses ws
                JOIN allstudy.lexemes l
                  ON l.lexeme_id = ws.lexeme_id AND l.record_status = 'ACTIVE'
                LEFT JOIN allstudy.sense_topics st
                  ON st.sense_id = ws.sense_id AND st.is_primary = TRUE AND st.is_active = TRUE
                LEFT JOIN allstudy.topics t
                  ON t.topic_id = st.topic_id AND t.record_status = 'ACTIVE'
                LEFT JOIN allstudy.topic_i18n ti_ko
                  ON ti_ko.topic_id = t.topic_id AND ti_ko.ui_lang_code = 'ko'
                LEFT JOIN allstudy.sense_sentences ss
                  ON ss.sense_id = ws.sense_id AND ss.is_primary = TRUE AND ss.is_active = TRUE
                LEFT JOIN allstudy.sentences s
                  ON s.sentence_id = ss.sentence_id AND s.record_status = 'ACTIVE'
                LEFT JOIN allstudy.sense_media sm
                  ON sm.sense_id = ws.sense_id AND sm.is_primary = TRUE AND sm.is_active = TRUE
                LEFT JOIN allstudy.media_assets ma
                  ON ma.media_id = sm.media_id AND ma.record_status = 'ACTIVE'
                WHERE ws.record_status = 'ACTIVE'
                  AND (:topic = '' OR t.topic_code = :topic)
                  AND (:hasMedia IS NULL
                       OR (:hasMedia = TRUE  AND ma.media_id IS NOT NULL)
                       OR (:hasMedia = FALSE AND ma.media_id IS NULL))
                ORDER BY ws.sense_id DESC
                LIMIT :limit
                """)
                .param("topic", topic)
                .param("hasMedia", hasMedia)
                .param("limit", safeLimit)
                .query((rs, rowNum) -> new AdminSenseItemResponse(
                        rs.getLong("sense_id"),
                        rs.getString("headword"),
                        rs.getString("topic_code"),
                        rs.getString("topic_name_ko"),
                        rs.getString("part_of_speech"),
                        rs.getString("definition_origin"),
                        rs.getString("example_content"),
                        rs.getObject("media_id", Long.class),
                        rs.getString("media_type"),
                        rs.getString("asset_url"),
                        rs.getString("poster_url"),
                        rs.getString("ai_prompt")
                ))
                .list();
    }

    /** AI 이미지·GIF·짧은 동영상 업로드 및 sense_media 연결 */
    @Transactional
    public MediaUploadResponse uploadSenseMedia(
            Long senseId,
            MultipartFile file,
            MultipartFile posterFile,
            String altText,
            String aiPrompt,
            Integer durationMs,
            String sourceCode,
            boolean setPrimary) {

        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("업로드할 미디어 파일이 비어 있습니다.");
        }

        Boolean senseExists = jdbcClient.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM allstudy.word_senses
                    WHERE sense_id = :senseId AND record_status = 'ACTIVE'
                )
                """).param("senseId", senseId).query(Boolean.class).single();
        if (!Boolean.TRUE.equals(senseExists)) {
            throw new IllegalArgumentException("존재하지 않는 senseId 입니다: " + senseId);
        }

        String mimeType = normalizeMime(file.getContentType(), file.getOriginalFilename());
        String ext = MIME_TO_EXT.get(mimeType);
        if (ext == null) {
            throw new IllegalArgumentException("지원하지 않는 파일 형식입니다: " + mimeType
                    + " (PNG, JPG, WebP, GIF, MP4, WebM만 허용)");
        }

        String mediaType = resolveMediaType(mimeType);
        String resolvedSource = ("CUSTOM_UPLOAD".equalsIgnoreCase(sourceCode))
                ? "CUSTOM_UPLOAD" : "AI_GENERATED";

        // 1) 메인 미디어 파일 로컬 볼륨 저장: /data/media/senses/{senseId}/{uuid}.{ext}
        String fileUuid = UUID.randomUUID().toString();
        String relativePath = "senses/" + senseId + "/" + fileUuid + "." + ext;
        saveFileToDisk(file, relativePath);
        String assetUrl = publicBasePath + "/" + relativePath;

        // 2) 선택 포스터(정지 썸네일) 이미지가 함께 올라오면 같이 저장
        String posterUrl = null;
        if (posterFile != null && !posterFile.isEmpty()) {
            String posterMime = normalizeMime(posterFile.getContentType(), posterFile.getOriginalFilename());
            String posterExt = MIME_TO_EXT.get(posterMime);
            if (posterExt != null && posterMime.startsWith("image/")) {
                String posterRel = "senses/" + senseId + "/" + fileUuid + "_poster." + posterExt;
                saveFileToDisk(posterFile, posterRel);
                posterUrl = publicBasePath + "/" + posterRel;
            }
        }

        // 3) media_assets INSERT
        String urlHash = sha256(assetUrl);
        String thumbUrl = "IMAGE".equals(mediaType) ? assetUrl : posterUrl;

        Long mediaId = jdbcClient.sql("""
                INSERT INTO allstudy.media_assets (
                    media_type, storage_type, asset_url, asset_url_hash,
                    thumb_url, poster_url, duration_ms, file_size_bytes,
                    mime_type, alt_text, ai_prompt,
                    source_code, external_id, license_type,
                    playback_status, record_status
                ) VALUES (
                    :mediaType, 'LOCAL_FS', :assetUrl, :urlHash,
                    :thumbUrl, :posterUrl, :durationMs, :fileSize,
                    :mimeType, :altText, :aiPrompt,
                    :sourceCode, :externalId, 'OWNED',
                    'VALID', 'ACTIVE'
                )
                RETURNING media_id
                """)
                .param("mediaType", mediaType)
                .param("assetUrl", assetUrl)
                .param("urlHash", urlHash)
                .param("thumbUrl", thumbUrl)
                .param("posterUrl", posterUrl)
                .param("durationMs", durationMs)
                .param("fileSize", file.getSize())
                .param("mimeType", mimeType)
                .param("altText", altText)
                .param("aiPrompt", aiPrompt)
                .param("sourceCode", resolvedSource)
                .param("externalId", fileUuid)
                .query(Long.class)
                .single();

        // 4) 대표 미디어 충돌 방지: setPrimary=true면 기존 대표를 먼저 FALSE로 내림
        boolean makePrimary = setPrimary;
        if (makePrimary) {
            jdbcClient.sql("""
                    UPDATE allstudy.sense_media
                    SET is_primary = FALSE, updated_at = NOW()
                    WHERE sense_id = :senseId AND is_primary = TRUE AND is_active = TRUE
                    """)
                    .param("senseId", senseId)
                    .update();
        } else {
            Boolean hasPrimary = jdbcClient.sql("""
                    SELECT EXISTS (
                        SELECT 1 FROM allstudy.sense_media
                        WHERE sense_id = :senseId AND is_primary = TRUE AND is_active = TRUE
                    )
                    """).param("senseId", senseId).query(Boolean.class).single();
            makePrimary = !Boolean.TRUE.equals(hasPrimary);
        }

        // 5) sense_media 연결
        jdbcClient.sql("""
                INSERT INTO allstudy.sense_media (
                    sense_id, media_id, match_method, is_primary, display_order, is_active
                ) VALUES (
                    :senseId, :mediaId, 'CURATED', :isPrimary, 1, TRUE
                )
                """)
                .param("senseId", senseId)
                .param("mediaId", mediaId)
                .param("isPrimary", makePrimary)
                .update();

        log.info("[AdminMedia] 업로드 완료: senseId={}, mediaId={}, type={}, url={}",
                senseId, mediaId, mediaType, assetUrl);

        return new MediaUploadResponse(
                senseId, mediaId, mediaType, mimeType, assetUrl, posterUrl, file.getSize(), makePrimary
        );
    }

    /** 연결된 미디어 비활성화(Soft Unlink) */
    @Transactional
    public void unlinkMedia(Long senseId, Long mediaId) {
        jdbcClient.sql("""
                UPDATE allstudy.sense_media
                SET is_primary = FALSE, is_active = FALSE, updated_at = NOW()
                WHERE sense_id = :senseId AND media_id = :mediaId
                """)
                .param("senseId", senseId)
                .param("mediaId", mediaId)
                .update();
    }

    private void saveFileToDisk(MultipartFile file, String relativePath) {
        try {
            Path target = storageRoot.resolve(relativePath).normalize();
            if (!target.startsWith(storageRoot)) {
                throw new IllegalArgumentException("잘못된 파일 저장 경로입니다.");
            }
            Files.createDirectories(target.getParent());
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new IllegalStateException("미디어 파일 저장에 실패했습니다: " + relativePath, e);
        }
    }

    private String resolveMediaType(String mimeType) {
        if ("image/gif".equals(mimeType)) return "GIF";
        if (mimeType.startsWith("video/")) return "VIDEO";
        return "IMAGE";
    }

    private String normalizeMime(String contentType, String filename) {
        if (contentType != null && MIME_TO_EXT.containsKey(contentType.toLowerCase(Locale.ROOT))) {
            return contentType.toLowerCase(Locale.ROOT);
        }
        String lower = (filename == null) ? "" : filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        return contentType == null ? "application/octet-stream" : contentType;
    }

    private String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}