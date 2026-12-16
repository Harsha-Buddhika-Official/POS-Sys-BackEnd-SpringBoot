package com.pos.backend.common.util;

import java.util.Locale;

public class TextUtils {
    private TextUtils() {}

    public static String collapseSpaces(String raw){
        return raw.trim().replaceAll("\\s+", " ");
    }

    public static String capitalize(String text){
        if(text.isEmpty()){
            return text;
        }
        return text.substring(0,1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    public static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
