package face;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FilenameFilter;
import java.sql.*;
import java.util.HashSet;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;

import org.bytedeco.javacpp.IntPointer;
import org.bytedeco.javacpp.DoublePointer;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.MatVector;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.opencv_videoio.VideoCapture;

import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_BGR2GRAY;
import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;
import static org.bytedeco.opencv.global.opencv_imgproc.rectangle;
import static org.bytedeco.opencv.global.opencv_imgproc.putText;
import static org.bytedeco.opencv.global.opencv_imgproc.FONT_HERSHEY_SIMPLEX;
import static org.bytedeco.opencv.global.opencv_imgproc.resize;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imread;
import static org.bytedeco.opencv.global.opencv_imgcodecs.IMREAD_GRAYSCALE;
import static org.bytedeco.opencv.global.opencv_core.CV_32SC1; 

public class FaceRecognition {

    // Database and file paths
    private static final String TRAINED_MODEL_PATH = "trained_model.yml";
    private static final String CASCADE_CLASSIFIER_PATH = "haarcascade_frontalface_default.xml";
    private static final String DATASET_PATH = "dataset/";
    private static final String URL = "jdbc:mysql://localhost:3306/attendance_db";
    private static final String USER = "root";
    private static final String PASS = "6595";

    private LBPHFaceRecognizer faceRecognizer;
    private CascadeClassifier faceDetector;
    private VideoCapture camera;
    private JFrame frame;
    private JLabel cameraFeed;
    private JButton stopButton;
    private Set<String> markedAttendance;
    private boolean isRunning;

    public FaceRecognition() {
        this.faceRecognizer = LBPHFaceRecognizer.create();
        this.faceDetector = new CascadeClassifier(CASCADE_CLASSIFIER_PATH);
        this.camera = new VideoCapture(0); // Use camera 0
        this.markedAttendance = new HashSet<>();
        this.isRunning = true;
    }
    
    public void trainModel() {
        File root = new File(DATASET_PATH);
        if (!root.exists() || !root.isDirectory()) {
            System.err.println("Dataset directory not found.");
            return;
        }
        
        // Update filename filter to include the new format: rollNo_id.png
        FilenameFilter imgFilter = (dir, name) -> name.toLowerCase().matches("\\d+_\\d+\\.png");
        File[] imageFiles = root.listFiles(imgFilter);

        if (imageFiles == null || imageFiles.length == 0) {
            System.err.println("No images found in the dataset directory. Cannot train the model.");
            return;
        }

        MatVector images = new MatVector();
        Mat labels = new Mat(imageFiles.length, 1, CV_32SC1);
        IntPointer labelsBuf = new IntPointer(labels.ptr());

        int count = 0;
        for (File imageFile : imageFiles) {
            try {
                String fileName = imageFile.getName();
                // Extract roll number from the filename (e.g., from "101_0.png", get "101")
                int label = Integer.parseInt(fileName.substring(0, fileName.indexOf('_')));
                
                Mat img = imread(imageFile.getAbsolutePath(), IMREAD_GRAYSCALE);
                if (img.empty()) {
                    System.err.println("Error reading image: " + imageFile.getAbsolutePath());
                    continue;
                }
                
                images.push_back(img);
                labelsBuf.put(count, label);
                count++;
            } catch (NumberFormatException e) {
                System.err.println("Skipping file with invalid name: " + imageFile.getName() + ". Filenames must be a number (e.g., 101.png).");
            }
        }
        
        if (images.size() == 0) {
            System.err.println("No valid images found for training after filtering invalid files.");
            return;
        }
        
        System.out.println("Starting to train the model with " + images.size() + " images...");
        
        try {
            faceRecognizer.train(images, labels);
            faceRecognizer.save(TRAINED_MODEL_PATH);
            System.out.println("Model trained and saved successfully to " + TRAINED_MODEL_PATH);
        } catch (Exception e) {
            System.err.println("Error during model training: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void startRecognition(JFrame parentFrame) {
        if (new File(TRAINED_MODEL_PATH).exists()) {
            faceRecognizer.read(TRAINED_MODEL_PATH);
            System.out.println("Trained model loaded successfully.");
        } else {
            System.err.println("Trained model file not found at: " + TRAINED_MODEL_PATH);
            JOptionPane.showMessageDialog(parentFrame, "Trained model not found. Please register students first.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (!new File(CASCADE_CLASSIFIER_PATH).exists()) {
            System.err.println("Cascade classifier file not found at: " + CASCADE_CLASSIFIER_PATH);
            JOptionPane.showMessageDialog(parentFrame, "Face detection file not found. Please ensure 'haarcascade_frontalface_default.xml' is in the project root.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        frame = new JFrame("Attendance System");
        frame.setLayout(new BorderLayout());
        frame.setSize(800, 600);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                isRunning = false;
                camera.release();
                parentFrame.setVisible(true);
            }
        });

        cameraFeed = new JLabel();
        cameraFeed.setHorizontalAlignment(SwingConstants.CENTER);
        frame.add(cameraFeed, BorderLayout.CENTER);

        stopButton = new JButton("Stop Attendance");
        stopButton.addActionListener(e -> {
            isRunning = false;
            frame.dispose();
            parentFrame.setVisible(true);
        });
        JPanel buttonPanel = new JPanel();
        buttonPanel.add(stopButton);
        frame.add(buttonPanel, BorderLayout.SOUTH);
        
        frame.setVisible(true);
        parentFrame.setVisible(false);

        new Thread(() -> {
            Mat matFrame = new Mat();
            while (isRunning && camera.read(matFrame)) {
                Mat grayFrame = new Mat();
                cvtColor(matFrame, grayFrame, COLOR_BGR2GRAY);

                RectVector detectedFaces = new RectVector();
                faceDetector.detectMultiScale(grayFrame, detectedFaces);

                if (detectedFaces.size() > 0) {
                    org.bytedeco.opencv.opencv_core.Rect faceRect = detectedFaces.get(0);
                    
                    rectangle(matFrame, faceRect, new org.bytedeco.opencv.opencv_core.Scalar(0, 255, 0, 1));
                    
                    Mat face = new Mat(grayFrame, faceRect);
                    resize(face, face, new org.bytedeco.opencv.opencv_core.Size(160, 160));
                    
                    IntPointer label = new IntPointer(1);
                    DoublePointer confidence = new DoublePointer(1);
                    
                    faceRecognizer.predict(face, label, confidence);
                    int predictedLabel = label.get();
                    double confidenceValue = confidence.get();
                    
                    if (confidenceValue < 80) { 
                        String rollNo = String.valueOf(predictedLabel);
                        String studentName = getStudentName(rollNo);
                        
                        if (studentName != null) {
                            String text = "Roll No: " + rollNo + " | Name: " + studentName;
                            putText(matFrame, text, new org.bytedeco.opencv.opencv_core.Point(faceRect.x(), faceRect.y() - 10), FONT_HERSHEY_SIMPLEX, 0.8, new org.bytedeco.opencv.opencv_core.Scalar(0, 255, 0, 255));
                            
                            if (!markedAttendance.contains(rollNo)) {
                                markAttendance(rollNo);
                                markedAttendance.add(rollNo);
                                System.out.println("Attendance marked for: " + studentName + " (" + rollNo + ")");
                            }
                        } else {
                            putText(matFrame, "Unknown", new org.bytedeco.opencv.opencv_core.Point(faceRect.x(), faceRect.y() - 10), FONT_HERSHEY_SIMPLEX, 0.8, new org.bytedeco.opencv.opencv_core.Scalar(0, 0, 255, 255));
                        }
                    } else {
                        putText(matFrame, "Unknown", new org.bytedeco.opencv.opencv_core.Point(faceRect.x(), faceRect.y() - 10), FONT_HERSHEY_SIMPLEX, 0.8, new org.bytedeco.opencv.opencv_core.Scalar(0, 0, 255, 255));
                    }
                }
                
                BufferedImage image = matToBufferedImage(matFrame);
                if (image != null) {
                    cameraFeed.setIcon(new ImageIcon(image));
                }
                
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
            camera.release();
        }).start();
    }

    private String getStudentName(String rollNo) {
        String studentName = null;
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            String sql = "SELECT name FROM students WHERE roll_no = ?";
            PreparedStatement stmt = conn.prepareStatement(sql);
            stmt.setString(1, rollNo);
            ResultSet rs = stmt.executeQuery();
            if (rs.next()) {
                studentName = rs.getString("name");
            }
        } catch (SQLException e) {
            e.printStackTrace();
        }
        return studentName;
    }
    
    private void markAttendance(String rollNo) {
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            String checkSql = "SELECT COUNT(*) FROM attendance_records WHERE roll_no = ? AND date = CURDATE()";
            PreparedStatement checkStmt = conn.prepareStatement(checkSql);
            checkStmt.setString(1, rollNo);
            ResultSet rs = checkStmt.executeQuery();
            if (rs.next() && rs.getInt(1) > 0) {
                return;
            }

            String insertSql = "INSERT INTO attendance_records (roll_no, date, time) VALUES (?, CURDATE(), CURTIME())";
            PreparedStatement insertStmt = conn.prepareStatement(insertSql);
            insertStmt.setString(1, rollNo);
            insertStmt.executeUpdate();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    private BufferedImage matToBufferedImage(Mat mat) {
        int width = mat.cols();
        int height = mat.rows();
        byte[] data = new byte[width * height * (int)mat.elemSize()];
        int type;
        mat.data().get(data);

        switch (mat.channels()) {
            case 1:
                type = BufferedImage.TYPE_BYTE_GRAY;
                break;
            case 3:
                type = BufferedImage.TYPE_3BYTE_BGR;
                byte[] bgrData = data;
                byte[] rgbData = new byte[bgrData.length];
                for (int i = 0; i < bgrData.length; i += 3) {
                    rgbData[i] = bgrData[i + 2];
                    rgbData[i + 1] = bgrData[i + 1];
                    rgbData[i + 2] = bgrData[i];
                }
                data = rgbData;
                type = BufferedImage.TYPE_3BYTE_BGR;
                break;
            default:
                return null;
        }

        BufferedImage image = new BufferedImage(width, height, type);
        image.getRaster().setDataElements(0, 0, width, height, data);
        return image;
    }
}