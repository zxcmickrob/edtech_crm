CREATE DATABASE IF NOT EXISTS edtech_crm
CHARACTER SET utf8mb4
COLLATE utf8mb4_unicode_ci;

USE edtech_crm;

-- 1. Пользователи
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
login VARCHAR(100) NOT NULL UNIQUE,
password_hash VARCHAR(255) NOT NULL,
full_name VARCHAR(150) NOT NULL,
role ENUM('DIRECTOR', 'TUTOR', 'MANAGER') NOT NULL,
specialization VARCHAR(100) NULL
);

-- 2. Ученики
CREATE TABLE IF NOT EXISTS students (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(150) NOT NULL,
grade VARCHAR(100) NULL,
contact_person VARCHAR(100) NULL,
phone VARCHAR(30) NULL,
telegram VARCHAR(100) NULL,
student_rate DECIMAL(10, 2) NOT NULL,
tutor_rate DECIMAL(10, 2) NOT NULL,
tutor_id BIGINT NOT NULL,
manager_id BIGINT NULL,
comment TEXT NULL,
status ENUM('TRIAL', 'ACTIVE') NOT NULL DEFAULT 'ACTIVE',
CONSTRAINT fk_students_tutor FOREIGN KEY (tutor_id) REFERENCES users(id),
CONSTRAINT fk_students_manager FOREIGN KEY (manager_id) REFERENCES users(id) ON DELETE SET NULL
);

-- 3. Расписания
CREATE TABLE IF NOT EXISTS schedules (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
student_id BIGINT NOT NULL,
tutor_id BIGINT NOT NULL,
day_of_week TINYINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
start_time TIME NOT NULL,
end_time TIME NOT NULL,
is_active BOOLEAN NOT NULL DEFAULT TRUE,
CONSTRAINT fk_schedules_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
CONSTRAINT fk_schedules_tutor FOREIGN KEY (tutor_id) REFERENCES users(id)
);

-- 4. Свободные окна
CREATE TABLE IF NOT EXISTS availability (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
tutor_id BIGINT NOT NULL,
slot_date DATE NOT NULL,
start_time TIME NOT NULL,
end_time TIME NOT NULL,
is_booked BOOLEAN NOT NULL DEFAULT FALSE,
CONSTRAINT fk_availability_tutor FOREIGN KEY (tutor_id) REFERENCES users(id),
INDEX idx_availability_tutor_date (tutor_id, slot_date)
);

-- 5. История выплат
CREATE TABLE IF NOT EXISTS payouts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
tutor_id BIGINT NOT NULL,
director_id BIGINT NOT NULL,
amount DECIMAL(10, 2) NOT NULL,
lessons_count INT NOT NULL,
paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
CONSTRAINT fk_payouts_tutor FOREIGN KEY (tutor_id) REFERENCES users(id),
CONSTRAINT fk_payouts_director FOREIGN KEY (director_id) REFERENCES users(id)
);

-- 6. Занятия
CREATE TABLE IF NOT EXISTS lessons (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
tutor_id BIGINT NOT NULL,
schedule_id BIGINT NULL,
lesson_date DATE NOT NULL,
start_time TIME NOT NULL,
end_time TIME NOT NULL,
lesson_type ENUM('REGULAR', 'TRIAL') NOT NULL DEFAULT 'REGULAR',
status ENUM('PLANNED', 'COMPLETED', 'PAID', 'CANCELLED') NOT NULL DEFAULT 'PLANNED',
price_total DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
tutor_share DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
payout_id BIGINT NULL,
CONSTRAINT fk_lessons_student FOREIGN KEY (student_id) REFERENCES students(id) ON DELETE CASCADE,
CONSTRAINT fk_lessons_tutor FOREIGN KEY (tutor_id) REFERENCES users(id),
CONSTRAINT fk_lessons_schedule FOREIGN KEY (schedule_id) REFERENCES schedules(id) ON DELETE SET NULL,
CONSTRAINT fk_lessons_payout FOREIGN KEY (payout_id) REFERENCES payouts(id) ON DELETE SET NULL,
INDEX idx_lessons_tutor_date (tutor_id, lesson_date),
INDEX idx_lessons_payout (tutor_id, status, payout_id)
);

-- 7. Чеки об оплате
CREATE TABLE IF NOT EXISTS payments (
id BIGINT AUTO_INCREMENT PRIMARY KEY,
lesson_id BIGINT NOT NULL,
amount DECIMAL(10, 2) NOT NULL,
receipt_path VARCHAR(255) NOT NULL,
status ENUM('PENDING', 'CONFIRMED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
reject_reason TEXT NULL,
uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
CONSTRAINT fk_payments_lesson FOREIGN KEY (lesson_id) REFERENCES lessons(id) ON DELETE CASCADE
);