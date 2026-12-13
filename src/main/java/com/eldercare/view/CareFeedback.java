package com.eldercare.view;

import java.util.List;
import java.util.regex.Pattern;

public final class CareFeedback {
    private static final Pattern SUPPLEMENT = Pattern.compile(
            "\\R\\h*\\R(?=Nội dung cần điều chỉnh: [^\\r\\n]+\\RĐề nghị: )");

    private CareFeedback() {}

    public static List<String> newestFirst(String feedback) {
        if (feedback == null || feedback.isBlank()) {
            return List.of();
        }
        return List.of(SUPPLEMENT.split(feedback)).reversed();
    }
}
