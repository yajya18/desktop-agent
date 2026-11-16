package com.agent.vision;

import java.awt.AWTException;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

public class ScreenCapturer {
    private final Robot robot;
    private final Rectangle screenBounds;

    public ScreenCapturer() {
        try {
            GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
            GraphicsDevice gd = ge.getDefaultScreenDevice();
            GraphicsConfiguration gc = gd.getDefaultConfiguration();
            
            this.screenBounds = gc.getBounds();
            this.robot = new Robot(gd);
            
            AffineTransform transform = gc.getDefaultTransform();
            System.out.printf("ScreenCapturer initialized. Bounds: %s, Scale X: %.2f, Scale Y: %.2f%n", 
                    screenBounds, transform.getScaleX(), transform.getScaleY());
            
            // Note: In the future, for high-res DPI awareness, we might want to use:
            // robot.createMultiResolutionScreenCapture(screenBounds)
            
        } catch (AWTException e) {
            throw new RuntimeException("Failed to initialize Robot for screen capture", e);
        }
    }

    public ScreenCapturer(Rectangle bounds) {
        this.robot = null;
        this.screenBounds = bounds != null ? bounds : new Rectangle(0, 0, 800, 600);
    }

    public BufferedImage capture() {
        if (robot == null) {
            return new BufferedImage(screenBounds.width, screenBounds.height, BufferedImage.TYPE_INT_RGB);
        }
        BufferedImage image = robot.createScreenCapture(screenBounds);
        // Return TYPE_INT_RGB as specified
        if (image.getType() != BufferedImage.TYPE_INT_RGB) {
            BufferedImage rgbImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            rgbImage.getGraphics().drawImage(image, 0, 0, null);
            return rgbImage;
        }
        return image;
    }

    public Rectangle getScreenBounds() {
        return screenBounds;
    }
}
