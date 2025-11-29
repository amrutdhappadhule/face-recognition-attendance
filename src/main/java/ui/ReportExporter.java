
package ui;

import db.DatabaseConnection; 
import java.io.File;
import java.io.FileOutputStream;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Component;
import java.awt.Frame; // Import Frame for casting

// Apache POI imports (for Excel XLSX file generation)
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

// JCalendar Import
import com.toedter.calendar.JDateChooser;

public class ReportExporter {

    private final Component parent; 
    // CRITICAL FIX: Changed "DD" (Day of Year) to "dd" (Day of Month)
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /**
     * Constructor requires a parent component to correctly display dialogs centered.
     */
    public ReportExporter(Component parent) {
        this.parent = parent;
    }
    
    /**
     * Prompts the user for a date range using a JCalendar picker, then exports data.
     */
    public void exportReport() {
        // 1. Get Date Range from User using the new dialog
        DateRange range = showDateRangeDialog();
        
        if (range == null) {
            // User cancelled the dialog
            return;
        }

        // Convert java.util.Date to String (YYYY-MM-DD) using the CORRECT pattern
        String startDate = DATE_FORMATTER.format(range.startDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
        String endDate = DATE_FORMATTER.format(range.endDate.toInstant().atZone(ZoneId.systemDefault()).toLocalDate());

        ResultSet rs = null;
        XSSFWorkbook workbook = null;
        Connection conn = null; // conn and stmt will be null here since getAttendanceRecordsByDateRange doesn't return them

        try {
            // 2. Fetch Data using the static method from your DatabaseConnection class
            // NOTE: We don't have access to conn/stmt from DatabaseConnection, so we only clean up rs here if needed.
            rs = DatabaseConnection.getAttendanceRecordsByDateRange(startDate, endDate);
            
            // Check if ResultSet is empty
            if (rs == null || !rs.isBeforeFirst()) {
                JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(parent), 
                                              "No attendance records found for the selected date range (" + startDate + " to " + endDate + ").", 
                                              "Export Failed", JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            ResultSetMetaData metaData = rs.getMetaData();
            int columnCount = metaData.getColumnCount();

            // 3. Create Excel Workbook and Sheet
            workbook = new XSSFWorkbook();
            XSSFSheet sheet = workbook.createSheet("Attendance Report");

            // --- Header Row (Row 0) ---
            Row headerRow = sheet.createRow(0);
            for (int i = 1; i <= columnCount; i++) {
                Cell cell = headerRow.createCell(i - 1);
                // Clean up column names for the header 
                cell.setCellValue(metaData.getColumnLabel(i).toUpperCase().replace("_", " "));
            }

            // --- Data Rows ---
            int rowNum = 1;
            while (rs.next()) {
                Row row = sheet.createRow(rowNum++);
                for (int i = 1; i <= columnCount; i++) {
                    Cell cell = row.createCell(i - 1);
                    Object value = rs.getObject(i);
                    
                    if (value != null) {
                        cell.setCellValue(value.toString());
                    } else {
                        cell.setCellValue("");
                    }
                }
            }
            
            // Adjust column widths automatically
            for (int i = 0; i < columnCount; i++) {
                sheet.autoSizeColumn(i);
            }

            // 4. Prompt User for Save Location
            JFileChooser fileChooser = new JFileChooser();
            fileChooser.setDialogTitle("Save Attendance Report");
            fileChooser.setSelectedFile(new File("Attendance_Report_" + startDate + "_to_" + endDate + ".xlsx"));
            int userSelection = fileChooser.showSaveDialog(SwingUtilities.getWindowAncestor(parent)); 

            if (userSelection == JFileChooser.APPROVE_OPTION) {
                File fileToSave = fileChooser.getSelectedFile();
                // Ensure file extension is correct
                if (!fileToSave.getAbsolutePath().toLowerCase().endsWith(".xlsx")) {
                    fileToSave = new File(fileToSave + ".xlsx");
                }

                // 5. Write to File
                try (FileOutputStream outputStream = new FileOutputStream(fileToSave)) {
                    workbook.write(outputStream);
                }
                JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(parent), 
                                              "Report successfully exported to:\n" + fileToSave.getAbsolutePath(), 
                                              "Export Complete", JOptionPane.INFORMATION_MESSAGE);
            }

        } catch (SQLException e) {
            JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(parent), "SQL Error while processing data: " + e.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
        } catch (Exception e) {
            JOptionPane.showMessageDialog(SwingUtilities.getWindowAncestor(parent), "An unexpected error occurred during export: " + e.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
        } finally {
            // 6. Resource Cleanup (We must close the ResultSet we received)
            // Note: Since ReportExporter relies on DatabaseConnection to close conn/pstmt, 
            // we only need to manually close workbook and rs here if DatabaseConnection didn't do it.
            if (rs != null) {
                try { rs.close(); } catch (SQLException e) { e.printStackTrace(); }
            }
            if (workbook != null) {
                try { workbook.close(); } catch (Exception e) { e.printStackTrace(); }
            }
        }
    }

    /**
     * Displays a custom dialog to select start and end dates using JDateChooser.
     * @return A DateRange object containing the selected dates, or null if cancelled.
     */
    private DateRange showDateRangeDialog() {
        // CRITICAL FIX HERE: Cast the result of getWindowAncestor to Frame 
        Frame ownerFrame = (Frame) SwingUtilities.getWindowAncestor(parent);
        JDialog dialog = new JDialog(ownerFrame, "Select Export Date Range", true); // Use Frame as parent
        
        dialog.setLayout(new BorderLayout(15, 15));
        dialog.setSize(380, 200);
        dialog.setLocationRelativeTo(ownerFrame);

        // Date Choosers
        JDateChooser startDateChooser = new JDateChooser();
        startDateChooser.setDateFormatString("yyyy-MM-dd");
        // Default to a week ago
        startDateChooser.setDate(Date.from(LocalDate.now().minusDays(7).atStartOfDay(ZoneId.systemDefault()).toInstant())); 
        
        JDateChooser endDateChooser = new JDateChooser();
        endDateChooser.setDateFormatString("yyyy-MM-dd");
        endDateChooser.setDate(new Date()); // Default to today

        JPanel inputPanel = new JPanel(new GridLayout(2, 2, 10, 10));
        inputPanel.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 10, 0, 10));
        inputPanel.add(new JLabel("  Select Start Date:"));
        inputPanel.add(startDateChooser);
        inputPanel.add(new JLabel("  Select End Date:"));
        inputPanel.add(endDateChooser);
        
        // Button Panel
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okButton = new JButton("Export Report");
        JButton cancelButton = new JButton("Cancel");

        // Holder for the result
        final DateRange[] result = new DateRange[1];

        okButton.addActionListener(e -> {
            Date start = startDateChooser.getDate();
            Date end = endDateChooser.getDate();

            if (start == null || end == null) {
                JOptionPane.showMessageDialog(dialog, "Please select both start and end dates.", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            if (start.after(end)) {
                 JOptionPane.showMessageDialog(dialog, "Start date cannot be after the end date.", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            
            result[0] = new DateRange(start, end);
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());

        buttonPanel.add(cancelButton);
        buttonPanel.add(okButton);

        dialog.add(inputPanel, BorderLayout.CENTER);
        dialog.add(buttonPanel, BorderLayout.SOUTH);
        
        dialog.setVisible(true); // Show the modal dialog

        return result[0];
    }
    
    /**
     * Simple internal class to hold the start and end dates.
     */
    private static class DateRange {
        Date startDate;
        Date endDate;

        public DateRange(Date startDate, Date endDate) {
            this.startDate = startDate;
            this.endDate = endDate;
        }
    }
    
    /**
     * This method is likely called by your main dashboard's action listener.
     */
    public void exportDummyReport() {
        exportReport();
    }
}
