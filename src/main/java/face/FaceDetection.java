package face;
import java.awt.Component;


import javax.swing.*;
// import java.awt.*;
import java.awt.image.BufferedImage;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.global.opencv_imgproc;
import org.bytedeco.opencv.global.opencv_objdetect;
import org.bytedeco.opencv.global.opencv_imgcodecs;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.opencv_videoio.VideoCapture;
import java.awt.image.DataBufferByte;

/**
 * Starter class for face detection and recognition.
 * This code uses JavaCV (OpenCV) and shows a simple webcam feed with face detection using Haar cascades.
 * It is intended as a starting point — you'll need to tune and expand it for full recognition and DB integration.
 */
public class FaceDetection {

    // Path to haarcascade (OpenCV provides cascades in the native library; you may include xml if needed)
    private static final String CASCADE_FILE = "haarcascade_frontalface_default.xml";

    public void startCameraAndRecognize(Component parent) {
        JFrame frame = new JFrame("Live Camera - Face Recognition (Preview)");
        frame.setSize(800,600);
        frame.setLocationRelativeTo(parent);
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);

        JLabel videoLabel = new JLabel();
        frame.add(videoLabel);
        frame.setVisible(true);

        // Open default camera (index 0)
        VideoCapture capture = new VideoCapture(0);
        if (!capture.isOpened()) {
            JOptionPane.showMessageDialog(frame, "Cannot open camera. Make sure webcam is available.", "Camera Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Load cascade classifier - ensure the cascade file is present or adjust path
        CascadeClassifier faceCascade = new CascadeClassifier(CASCADE_FILE);
        if (faceCascade.empty()) {
            System.err.println("Warning: Could not load cascade file. Face detection may fail. Provide the XML in project folder.");
        }

        Mat frameMat = new Mat();
        while (capture.read(frameMat)) {
            if (frameMat.empty()) break;
            Mat gray = new Mat();
            opencv_imgproc.cvtColor(frameMat, gray, opencv_imgproc.COLOR_BGR2GRAY);

            RectVector faces = new RectVector();
            faceCascade.detectMultiScale(gray, faces);

            // Draw rectangles on detected faces
            for (int i = 0; i < faces.size(); i++) {
                Rect r = faces.get(i);
                opencv_imgproc.rectangle(frameMat, new Point(r.x(), r.y()), new Point(r.x()+r.width(), r.y()+r.height()), new Scalar(0,255,0,0), 2, 0, 0);
            }

            // Convert Mat to BufferedImage for display
            BufferedImage img = matToBufferedImage(frameMat);
            if (img != null) {
                ImageIcon icon = new ImageIcon(img);
                videoLabel.setIcon(icon);
                videoLabel.repaint();
            }

            // Sleep a bit
            try { Thread.sleep(33); } catch (InterruptedException e) { break; }
        }

        capture.release();
        frame.dispose();
    }

    private BufferedImage matToBufferedImage(Mat mat) {
        int type = BufferedImage.TYPE_3BYTE_BGR;
        if (mat.channels() == 1) {
            type = BufferedImage.TYPE_BYTE_GRAY;
        }
        int bufferSize = mat.channels()*mat.cols()*mat.rows();
        byte[] b = new byte[bufferSize];
        mat.data().get(b);
        BufferedImage image = new BufferedImage(mat.cols(), mat.rows(), type);
        final byte[] targetPixels = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        System.arraycopy(b, 0, targetPixels, 0, b.length);
        return image;
    }
}
