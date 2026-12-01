package com.platform.admin.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** 兼容前端可能送出的多种时间格式，统一转本地（Asia/Shanghai）LocalDateTime。 */
public final class Dates {

    private Dates() {
    }

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SPACE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter MINUTE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public static LocalDateTime parse(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        String t = s.trim();
        LocalDateTime dt = tryLocalDateTime(t);
        if (dt != null) {
            return dt;
        }
        try {
            return OffsetDateTime.parse(t).atZoneSameInstant(ZONE).toLocalDateTime();
        } catch (Exception ignore) {
            // fallthrough
        }
        try {
            return Instant.parse(t).atZone(ZONE).toLocalDateTime();
        } catch (Exception ignore) {
            // fallthrough
        }
        try {
            return LocalDate.parse(t).atStartOfDay();
        } catch (Exception ignore) {
            // fallthrough
        }
        return null;
    }

    private static LocalDateTime tryLocalDateTime(String t) {
        try {
            return LocalDateTime.parse(t);
        } catch (Exception ignore) {
            // fallthrough
        }
        try {
            return LocalDateTime.parse(t.replace(' ', 'T'));
        } catch (Exception ignore) {
            // fallthrough
        }
        try {
            return LocalDateTime.parse(t, SPACE_FMT);
        } catch (Exception ignore) {
            // fallthrough
        }
        try {
            return LocalDateTime.parse(t, MINUTE_FMT);
        } catch (Exception ignore) {
            // fallthrough
        }
        return null;
    }
}
