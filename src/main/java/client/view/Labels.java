package client.view;

import client.controller.TrainingGateway.Role;

final class Labels {
    static String type(String t) { return t.equals("TECHNICAL_WORKSHOP") ? "ورشة تقنية" : "دورة بشهادة"; }

    static String status(String s) {
        return switch (s) {
            case "ENROLLED" -> "مسجّل";
            case "WAITLISTED" -> "في الانتظار";
            case "COMPLETED" -> "مكتملة";
            default -> "ملغاة";
        };
    }

    static String role(Role r) {
        return switch (r) {
            case STUDENT -> "طالب";
            case TRAINER -> "مدرّب";
            case ADMIN -> "أدمن";
        };
    }
}
