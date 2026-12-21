package com.neuralknights.parakh.plan;

import com.neuralknights.parakh.common.ApiException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import org.springframework.http.HttpStatus;

/** Safe request-body parsing helpers for Care Plan controllers (always maps bad input to 400 VALIDATION_ERROR). */
final class PlanInputParser {

    private PlanInputParser() {}

    static Map<String, Object> requireBody(Map<String, Object> body) {
        if (body == null) {
            throw badRequest("Request body is required", null);
        }
        return body;
    }

    static String requireNonBlankString(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            throw badRequest(field + " is required", field);
        }
        if (!(value instanceof String str)) {
            throw badRequest(field + " must be a string", field);
        }
        String trimmed = str.trim();
        if (trimmed.isEmpty()) {
            throw badRequest(field + " cannot be blank", field);
        }
        return trimmed;
    }

    static String optionalNonBlankStringWhenPresent(Map<String, Object> body, String field) {
        if (!body.containsKey(field)) {
            return null;
        }
        Object value = body.get(field);
        if (!(value instanceof String str) || str.isBlank()) {
            throw badRequest(field + " cannot be blank", field);
        }
        return str.trim();
    }

    static String optionalString(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String str)) {
            throw badRequest(field + " must be a string", field);
        }
        return str;
    }

    static Long optionalLong(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            return null;
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            return ((Number) value).longValue();
        }
        if (value instanceof BigInteger bigInt) {
            try {
                return bigInt.longValueExact();
            } catch (ArithmeticException e) {
                throw badRequest(field + " is out of range", field);
            }
        }
        if (value instanceof BigDecimal bigDec) {
            try {
                return bigDec.longValueExact();
            } catch (ArithmeticException e) {
                throw badRequest(field + " must be a valid integer", field);
            }
        }
        if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d) || Math.rint(d) != d) {
                throw badRequest(field + " must be a valid integer", field);
            }
            if (d < Long.MIN_VALUE || d > Long.MAX_VALUE) {
                throw badRequest(field + " is out of range", field);
            }
            return (long) d;
        }
        if (value instanceof String str) {
            String trimmed = str.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            try {
                return Long.parseLong(trimmed);
            } catch (NumberFormatException e) {
                throw badRequest(field + " must be a valid integer", field);
            }
        }
        throw badRequest(field + " must be a valid integer", field);
    }

    static long requireLong(Map<String, Object> body, String field) {
        Long value = optionalLong(body, field);
        if (value == null) {
            throw badRequest(field + " is required", field);
        }
        return value;
    }

    static LocalDate optionalLocalDate(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String str)) {
            throw badRequest(field + " must be a valid ISO-8601 date (YYYY-MM-DD)", field);
        }
        String trimmed = str.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw badRequest(field + " must be a valid ISO-8601 date (YYYY-MM-DD)", field);
        }
    }

    static LocalDate requireLocalDate(Map<String, Object> body, String field) {
        LocalDate value = optionalLocalDate(body, field);
        if (value == null) {
            throw badRequest(field + " is required", field);
        }
        return value;
    }

    static OffsetDateTime optionalOffsetDateTime(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            return null;
        }
        if (!(value instanceof String str)) {
            throw badRequest(field + " must be a valid ISO-8601 date-time with offset", field);
        }
        String trimmed = str.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(trimmed);
        } catch (DateTimeParseException e) {
            throw badRequest(field + " must be a valid ISO-8601 date-time with offset", field);
        }
    }

    static OffsetDateTime requireOffsetDateTime(Map<String, Object> body, String field) {
        OffsetDateTime value = optionalOffsetDateTime(body, field);
        if (value == null) {
            throw badRequest(field + " is required", field);
        }
        return value;
    }

    static Boolean optionalBoolean(Map<String, Object> body, String field) {
        Object value = body.get(field);
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String str) {
            String trimmed = str.trim();
            if (trimmed.equalsIgnoreCase("true")) {
                return Boolean.TRUE;
            }
            if (trimmed.equalsIgnoreCase("false")) {
                return Boolean.FALSE;
            }
        }
        throw badRequest(field + " must be a boolean", field);
    }

    static ApiException badRequest(String message, String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, field);
    }
}
