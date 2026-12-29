package client.controller;

import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

/** Student identity only. Passwords and roles are not part of the account data. */
public record StudentRegistration(String firstName, String lastName, String email) {
    private static final Pattern EMAIL = Pattern.compile(
            "[^@\\s.]+(?:\\.[^@\\s.]+)*@[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?(?:\\.[\\p{L}\\p{N}](?:[\\p{L}\\p{N}-]*[\\p{L}\\p{N}])?)+",
            Pattern.UNICODE_CHARACTER_CLASS);

    public StudentRegistration {
        firstName = firstName.strip();
        lastName = lastName.strip();
        email = email.strip().toLowerCase(Locale.ROOT);
    }

    public void validate(char[] password) throws AppException {
        if (firstName.isEmpty() || lastName.isEmpty())
            throw new AppException("الاسم مطلوب","أدخل الاسم الأول واسم العائلة.");
        if (firstName.codePointCount(0,firstName.length()) > 150 || lastName.codePointCount(0,lastName.length()) > 150)
            throw new AppException("الاسم طويل","الحد الأقصى لكل جزء من الاسم 150 حرفاً.");
        if (email.length() > 254 || !EMAIL.matcher(email).matches())
            throw new AppException("البريد الإلكتروني","أدخل بريداً إلكترونياً صحيحاً.");
        if (Character.codePointCount(password,0,password.length) < 8 || CharBuffer.wrap(password).chars().allMatch(Character::isWhitespace))
            throw new AppException("كلمة المرور","استخدم 8 أحرف على الأقل لكلمة المرور.");
        if (password.length > 72 || StandardCharsets.UTF_8.encode(CharBuffer.wrap(password)).remaining() > 72)
            throw new AppException("كلمة المرور","كلمة المرور طويلة جداً. استخدم كلمة أقصر.");
    }
}
