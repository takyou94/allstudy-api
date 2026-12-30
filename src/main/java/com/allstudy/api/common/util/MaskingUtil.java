package com.allstudy.api.common.util;

/**
 * 개인정보 응답 마스킹 유틸리티
 **/
public class MaskingUtil {
    private MaskingUtil() {}

    /**
     * 이름의 첫 글자와 마지막 글자만 남기고 가운데를 모두 *로 마스킹
     * - 2자: "공유" -> "공*
     * - 3자: "홍길동" -> "홍*동"
     * - 4자: "남궁길동" -> "남**동"
     **/
    public static String maskName(String name) {
        if (name == null) {
            return null;
        }

        String trimmed = name.trim();

        if (trimmed.isEmpty()) {
            return null;
        }

        int[] codePoints = trimmed.codePoints().toArray();
        int len = codePoints.length;

        if (len == 1) {
            return "*";
        }

        if (len == 2) {
            return new String(codePoints, 0, 1) + "*";
        }

        String first = new String(codePoints, 0, 1);
        String last  = new String(codePoints, len - 1, 1);
        return first + "*".repeat(len - 2) + last;
    }
}
