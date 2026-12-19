package server.mapper;

import server.entity.User;
import shared.dto.UserDTO;

// add-by-diaf | 2026-12-19
// تحويل بيانات المستخدم من Entity إلى DTO
// بدون نقل passwordHash إلى الكلاينت

public class UserMapper {

    public static UserDTO toDTO(User user) {

        return new UserDTO(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail()
        );
    }
}