package server.mapper;

import server.entity.Student;
import shared.dto.StudentDTO;

// add-by-diaf | 2026-12-19
// تحويل Student Entity إلى StudentDTO
// استخدام UserMapper لتحويل بيانات الحساب بسبب Composition

public class StudentMapper {

    public static StudentDTO toDTO(Student student) {

        return new StudentDTO(
                student.getId(),
                UserMapper.toDTO(student.getUser()),
                student.getStudentNumber()
        );
    }
}