
package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement; 
import java.time.LocalDate; 
import javax.swing.JOptionPane;

public class DatabaseConnection {
    private static final String URL = "jdbc:mysql://localhost:3306/attendance_db";
    private static final String USER = "root";
    private static final String PASSWORD = "6595"; 

    // --- Database Table and Column Constants (CRITICAL FIX) ---
    private static final String STUDENT_TABLE = "students"; // Correct table name
    private static final String ATTENDANCE_TABLE = "attendance_records"; // Correct table name
    // Student Name column in the 'students' table is confirmed to be 'name'.
    private static final String STUDENT_NAME_COLUMN = "name"; 
    // Attendance timestamp column is confirmed to be 'mark_time'.
    private static final String MARK_TIME_COLUMN = "mark_time"; 

    // Get DB connection
    public static Connection getConnection() throws Exception {
        // Ensure MySQL Driver is loaded (though modern JDBC does this automatically)
        // Class.forName("com.mysql.cj.jdbc.Driver"); 
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }

    /**
     * Helper method to safely close JDBC resources used with PreparedStatement.
     */
    public static void closeResources(ResultSet rs, PreparedStatement pstmt, Connection conn) {
        try {
            if (rs != null) rs.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
        try {
            if (pstmt != null) pstmt.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
        try {
            if (conn != null) conn.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * Helper method to safely close JDBC resources used with generic Statement.
     */
    public static void closeResources(ResultSet rs, Statement stmt, Connection conn) {
        try {
            if (rs != null) rs.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
        try {
            if (stmt != null) stmt.close(); // Use generic Statement close
        } catch (SQLException e) {
            e.printStackTrace();
        }
        try {
            if (conn != null) conn.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /**
     * Registers a new student into the database.
     * Assumes roll_no is the primary key and is unique.
     */
    public static boolean registerStudent(String rollNo, String studentName) {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection(); 
            
            String sql = "INSERT INTO " + STUDENT_TABLE + " (roll_no, " + STUDENT_NAME_COLUMN + ") VALUES (?, ?)";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, rollNo);
            pstmt.setString(2, studentName);
            
            int rowsAffected = pstmt.executeUpdate();
            return rowsAffected > 0;
            
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) { // MySQL error code for Duplicate Entry for primary key
                JOptionPane.showMessageDialog(null, "Error: Roll Number " + rollNo + " already registered.", 
                                              "Registration Failed", JOptionPane.ERROR_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(null, "Database error during registration: " + e.getMessage(), 
                                              "DB Error", JOptionPane.ERROR_MESSAGE);
            }
            e.printStackTrace();
            return false;
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Connection error: " + e.getMessage(), 
                                          "Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
            return false;
        } finally {
            closeResources(null, pstmt, conn);
        }
    }

    /**
     * Looks up a student's name using their roll number.
     * This is used by the main attendance marking feature.
     */
    public static String getStudentNameByRollNo(String rollNo) {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        String studentName = null;

        try {
            conn = getConnection();
            // FIXED: Selecting the 'name' column
            String sql = "SELECT " + STUDENT_NAME_COLUMN + " FROM " + STUDENT_TABLE + " WHERE roll_no = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, rollNo);
            
            rs = pstmt.executeQuery();
            if (rs.next()) {
                
                studentName = rs.getString(STUDENT_NAME_COLUMN); 
            }
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Error fetching student name: " + e.getMessage(), 
                                          "DB Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
        } finally {
            closeResources(rs, pstmt, conn);
        }
        return studentName;
    }

    /**
     * Marks a student's attendance for the current time.
     */
    public static void markAttendance(String rollNo) throws Exception {
        try (Connection conn = getConnection()) {
            // Corrected table and column names: roll_no, mark_time
            String sql = "INSERT INTO " + ATTENDANCE_TABLE + "(roll_no, " + MARK_TIME_COLUMN + ") VALUES(?, NOW())";
            PreparedStatement stmt = conn.prepareStatement(sql);
            stmt.setString(1, rollNo);
            stmt.executeUpdate();
            System.out.println("✅ Attendance marked for Roll Number " + rollNo);
        } catch (SQLException e) {
            JOptionPane.showMessageDialog(null, "Database error during attendance mark: " + e.getMessage(), 
                                          "DB Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
        }
    }

    // --- REPORTING METHODS (Updated to use the correct columns) ---

    /**
     * Fetches ALL attendance records for export or "View All" button.
     * Uses a JOIN to include the student name from the students table.
     * NOTE: We alias sd.name as 'student_name' to match the Java code in ReportViewer.
     * @return A ResultSet containing all historical data.
     */
    public static ResultSet getAllAttendanceRecords() {
        Connection conn = null;
        Statement stmt = null;
        ResultSet rs = null;
        
        // FIXED: Selecting 'sd.name AS student_name'
        String query = "SELECT ar.id, sd.roll_no, sd.name AS student_name, ar." + MARK_TIME_COLUMN + " " +
                       "FROM " + ATTENDANCE_TABLE + " ar " +
                       "LEFT JOIN " + STUDENT_TABLE + " sd ON ar.roll_no = sd.roll_no " +
                       "ORDER BY ar." + MARK_TIME_COLUMN + " DESC";

        try {
            conn = getConnection(); 
            stmt = conn.createStatement();
            rs = stmt.executeQuery(query);
            return rs;
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Database Error during ALL data fetch: " + e.getMessage(), "DB Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
            closeResources(rs, stmt, conn); 
            return null;
        }
    }

    /**
     * Fetches attendance records within a specified date range.
     * Uses a JOIN to include the student name.
     * NOTE: We alias sd.name as 'student_name' to match the Java code in ReportViewer.
     * @param startDate The start date (YYYY-MM-DD).
     * @param endDate The end date (YYYY-MM-DD).
     * @return A ResultSet containing the filtered data.
     */
    public static ResultSet getAttendanceRecordsByDateRange(String startDate, String endDate) {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        // FIXED: Selecting 'sd.name AS student_name'
        String query = "SELECT ar.id, sd.roll_no, sd.name AS student_name, ar." + MARK_TIME_COLUMN + " " +
                       "FROM " + ATTENDANCE_TABLE + " ar " +
                       "LEFT JOIN " + STUDENT_TABLE + " sd ON ar.roll_no = sd.roll_no " +
                       "WHERE DATE(ar." + MARK_TIME_COLUMN + ") BETWEEN ? AND ? ORDER BY ar." + MARK_TIME_COLUMN + " ASC";

        try {
            conn = getConnection(); 
            pstmt = conn.prepareStatement(query);
            pstmt.setString(1, startDate);
            pstmt.setString(2, endDate);
            
            rs = pstmt.executeQuery();
            // Caller (ReportViewer/Exporter) must close resources.
            return rs;

        } catch (Exception e) { 
            JOptionPane.showMessageDialog(null, "Database Error during date range fetch: " + e.getMessage(), "DB Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
            closeResources(rs, pstmt, conn); 
            return null;
        } 
    }
    
    /**
     * Fetches attendance records for the current date (Today's data).
     * @return A ResultSet containing today's data.
     */
    public static ResultSet getTodayAttendanceRecords() {
        // Calls the range method using the current date for both start and end
        return getAttendanceRecordsByDateRange(LocalDate.now().toString(), LocalDate.now().toString());
    }
}
