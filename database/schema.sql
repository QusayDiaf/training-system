CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `first_name` varchar(150) NOT NULL,
  `last_name` varchar(150) NOT NULL,
  `email` varchar(254) NOT NULL,
  `password_hash` varchar(255) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_users_email` (`email`),
  CONSTRAINT `chk_first_name` CHECK ((char_length(trim(`first_name`)) > 0)),
  CONSTRAINT `chk_last_name` CHECK ((char_length(trim(`last_name`)) > 0)),
  CONSTRAINT `chk_users_email` CHECK ((char_length(trim(`email`)) > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `students` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `student_number` varchar(30) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `user_id` (`user_id`),
  UNIQUE KEY `student_number` (`student_number`),
  CONSTRAINT `students_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `instructors` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `specialization` varchar(120) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `user_id` (`user_id`),
  CONSTRAINT `instructors_ibfk_1` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `admins` (
  `user_id` bigint NOT NULL,
  `granted_at` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`user_id`),
  CONSTRAINT `fk_admins_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `training_courses` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `title` varchar(150) NOT NULL,
  `course_type` enum('TECHNICAL_WORKSHOP','CERTIFICATION_COURSE') NOT NULL,
  `instructor_id` bigint NOT NULL,
  `capacity` int NOT NULL,
  `registration_start` datetime NOT NULL,
  `registration_end` datetime NOT NULL,
  `start_date` datetime NOT NULL,
  `end_date` datetime NOT NULL,
  `is_certificate_accredited` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  KEY `instructor_id` (`instructor_id`),
  CONSTRAINT `training_courses_ibfk_1` FOREIGN KEY (`instructor_id`) REFERENCES `instructors` (`id`),
  CONSTRAINT `training_courses_chk_1` CHECK (((`registration_start` < `registration_end`) and (`registration_end` <= `start_date`) and (`start_date` < `end_date`))),
  CONSTRAINT `training_courses_chk_2` CHECK ((`is_certificate_accredited` in (0,1))),
  CONSTRAINT `training_courses_chk_3` CHECK ((`capacity` > 0)),
  CONSTRAINT `training_courses_chk_4` CHECK ((char_length(trim(`title`)) > 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `course_prerequisites` (
  `course_id` bigint NOT NULL,
  `prerequisite_course_id` bigint NOT NULL,
  PRIMARY KEY (`course_id`,`prerequisite_course_id`),
  KEY `prerequisite_course_id` (`prerequisite_course_id`),
  CONSTRAINT `course_prerequisites_ibfk_1` FOREIGN KEY (`course_id`) REFERENCES `training_courses` (`id`),
  CONSTRAINT `course_prerequisites_ibfk_2` FOREIGN KEY (`prerequisite_course_id`) REFERENCES `training_courses` (`id`),
  CONSTRAINT `course_prerequisites_chk_1` CHECK ((`course_id` <> `prerequisite_course_id`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `enrolled_trainees` (
  `course_id` bigint NOT NULL,
  `student_id` bigint NOT NULL,
  `status` enum('ENROLLED','COMPLETED','CANCELLED') NOT NULL DEFAULT 'ENROLLED',
  `enrolled_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  `final_score` decimal(5,2) DEFAULT NULL,
  PRIMARY KEY (`course_id`,`student_id`),
  KEY `ix_enrolled_status` (`course_id`,`status`),
  KEY `student_id` (`student_id`),
  CONSTRAINT `enrolled_trainees_ibfk_1` FOREIGN KEY (`course_id`) REFERENCES `training_courses` (`id`),
  CONSTRAINT `enrolled_trainees_ibfk_2` FOREIGN KEY (`student_id`) REFERENCES `students` (`id`),
  CONSTRAINT `enrolled_trainees_chk_1` CHECK (((`final_score` is null) or (`final_score` between 0 and 100)))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `waitlist_entries` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `course_id` bigint NOT NULL,
  `student_id` bigint NOT NULL,
  `joined_at` datetime(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (`id`),
  UNIQUE KEY `course_id` (`course_id`,`student_id`),
  KEY `ix_queue` (`course_id`,`id`),
  KEY `student_id` (`student_id`),
  CONSTRAINT `waitlist_entries_ibfk_1` FOREIGN KEY (`course_id`) REFERENCES `training_courses` (`id`),
  CONSTRAINT `waitlist_entries_ibfk_2` FOREIGN KEY (`student_id`) REFERENCES `students` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
