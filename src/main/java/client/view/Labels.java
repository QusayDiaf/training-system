package client.view;

import client.controller.TrainingGateway.Role;
import shared.dto.*;
import java.awt.Color;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class Labels {
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("ar"));
    static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("dd/MM/yy HH:mm",Locale.ROOT);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss",Locale.ROOT);

    static String type(String t) { return t.equals("TECHNICAL_WORKSHOP") ? "ورشة تقنية" : "دورة بشهادة"; }

    static String registration(CourseDTO c) {
        if (!c.registrationOpen()) return c.registrationStart().isAfter(LocalDateTime.now()) ? "قريباً" : "مغلق";
        return c.availableSeats() > 0 ? "مفتوح" : "قائمة انتظار";
    }

    static String status(String s) {
        return switch (s) {
            case "ENROLLED" -> "مسجّل";
            case "WAITLISTED" -> "في الانتظار";
            case "COMPLETED" -> "مكتملة";
            case "CANCELLED" -> "ملغاة";
            default -> "غير معروف";
        };
    }

    static String score(EnrollmentDTO e) {
        return e.finalScore() == null ? "—" : e.finalScore().stripTrailingZeros().toPlainString();
    }

    static Color color(String status) {
        return switch (status) {
            case "مسجّل", "مفتوح" -> Ui.SUCCESS;
            case "في الانتظار", "قائمة انتظار" -> Ui.WAITING;
            case "ملغاة", "مغلق" -> Ui.DANGER;
            case "مكتملة", "قريباً" -> Ui.BRONZE;
            default -> Ui.INK;
        };
    }

    static String role(Role r) {
        return switch (r) {
            case STUDENT -> "طالب";
            case TRAINER -> "مدرّب";
            case ADMIN -> "مشرف";
        };
    }
}
