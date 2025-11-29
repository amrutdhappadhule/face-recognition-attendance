# FaceRecognitionAttendance (Starter)

This is a starter Maven Java project (VS Code friendly) for a Face Recognition Attendance System using JavaCV (OpenCV wrapper) and MySQL.

**Defaults**
- MySQL user: root
- MySQL password: root
- Login credentials (hardcoded): admin / 123
- Database name: attendance_db

**How to run (after unzipping)**

1. Create the database and tables in MySQL:
```sql
CREATE DATABASE attendance_db;
USE attendance_db;

CREATE TABLE students (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100),
    roll_no VARCHAR(20) UNIQUE,
    face_encoding BLOB
);

CREATE TABLE attendance (
    id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT,
    timestamp DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (student_id) REFERENCES students(id)
);
```

2. Open the folder in VS Code and ensure Java extension pack is installed.

3. To build and run:
```bash
mvn clean install
mvn exec:java
```

Note: The face detection/recognition code contains starter implementations and placeholders. You will need to adjust camera index, and tune recognizer/training for best results.
