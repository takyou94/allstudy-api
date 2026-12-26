package com.allstudy.api.controller;

import com.allstudy.api.dto.StudySenseCardResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/study")
@RequiredArgsConstructor
public class StudyCardController {

    private final JdbcClient jdbcClient;

    /** 예: GET /api/study/cards?topic=travel&limit=20 */
    @GetMapping("/cards")
    public ResponseEntity<List<StudySenseCardResponse>> getCards(
            @RequestParam(defaultValue = "travel") String topic,
            @RequestParam(defaultValue = "20") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 100);

        List<StudySenseCardResponse> cards = jdbcClient.sql("""
                SELECT
                    sense_id,
                    headword,
                    topic_code,
                    topic_name_ko,
                    part_of_speech,
                    definition_origin,
                    phonetic_text,
                    word_audio_url,
                    word_tts_locale,
                    word_tts_text,
                    example_content,
                    example_highlight_word,
                    example_tts_locale,
                    media_type,
                    media_mime_type,
                    image_url,
                    media_poster_url,
                    media_alt_text
                FROM allstudy.v_study_sense_card
                WHERE topic_code = :topic
                ORDER BY frequency_score DESC NULLS LAST, sense_id ASC
                LIMIT :limit
                """)
                .param("topic", topic.trim().toLowerCase())
                .param("limit", safeLimit)
                .query((rs, rowNum) -> new StudySenseCardResponse(
                        rs.getLong("sense_id"),
                        rs.getString("headword"),
                        rs.getString("topic_code"),
                        rs.getString("topic_name_ko"),
                        rs.getString("part_of_speech"),
                        rs.getString("definition_origin"),
                        rs.getString("phonetic_text"),
                        rs.getString("word_audio_url"),
                        rs.getString("word_tts_locale"),
                        rs.getString("word_tts_text"),
                        rs.getString("example_content"),
                        rs.getString("example_highlight_word"),
                        rs.getString("example_tts_locale"),
                        rs.getString("media_type"),
                        rs.getString("media_mime_type"),
                        rs.getString("image_url"),
                        rs.getString("media_poster_url"),
                        rs.getString("media_alt_text")
                ))
                .list();

        return ResponseEntity.ok(cards);
    }
}