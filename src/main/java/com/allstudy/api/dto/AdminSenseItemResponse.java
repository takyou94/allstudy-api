package com.allstudy.api.dto;

public record AdminSenseItemResponse(
        Long senseId,
        String headword,
        String topicCode,
        String topicNameKo,
        String partOfSpeech,
        String definitionOrigin,
        String exampleContent,
        Long mediaId,
        String mediaType,
        String mediaUrl,
        String mediaPosterUrl,
        String aiPrompt
) {}