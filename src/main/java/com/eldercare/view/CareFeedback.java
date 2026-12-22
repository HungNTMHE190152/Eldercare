package com.eldercare.view;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

public final class CareFeedback {
    private static final Pattern SUPPLEMENT = Pattern.compile(
            "\\R\\h*\\R(?=Nội dung cần điều chỉnh: [^\\r\\n]+\\RĐề nghị: )");

    private CareFeedback() {}

    public static List<String> activities(String description) {
        var items = new LinkedHashSet<String>();
        String schedule = null;
        for (String line : (description == null ? "" : description).lines().toList()) {
            String item;
            if (line.startsWith("• ")) {
                item = line.substring(2).strip();
                schedule = null;
                if (item.equals("Lịch chăm sóc hằng ngày")) {
                    schedule = "Hằng ngày";
                    continue;
                }
                if (item.matches("Lịch riêng ngày [0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    String[] date = item.substring(item.lastIndexOf(' ') + 1).split("-");
                    schedule = date[2] + "/" + date[1] + "/" + date[0];
                    continue;
                }
                item = item.replaceFirst(" \\([^()]* · [^()]*\\)$", "").strip();
            } else if (schedule != null && line.matches("[0-9]{2}:[0-9]{2} · .+")) {
                item = schedule + " · " + line.strip();
            } else {
                continue;
            }
            if (!item.isBlank()) items.add(item.length() > 156 ? item.substring(0, 155) + "…" : item);
        }
        return List.copyOf(items);
    }

    public static List<String> newestFirst(String feedback) {
        if (feedback == null || feedback.isBlank()) {
            return List.of();
        }
        return List.of(SUPPLEMENT.split(feedback)).reversed();
    }
}
