package com.allstudy.api.dto;

public record StudySenseCardResponse(
        Long senseId,
        String headword,
        String topicCode,
        String topicNameKo,
        String partOfSpeech,
        String definitionOrigin,
        String phoneticText,
        String wordAudioUrl,
        String wordTtsLocale,
        String wordTtsText,
        String exampleContent,
        String exampleHighlightWord,
        String exampleTtsLocale,
        String mediaType,
        String mediaMimeType,
        String mediaUrl,
        String mediaPosterUrl,
        String mediaAltText
) {}