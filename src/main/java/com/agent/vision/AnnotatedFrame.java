package com.agent.vision;

import javax.imageio.ImageIO;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Map;

public record AnnotatedFrame(
        BufferedImage annotatedImage,
        Map<Integer, Point> markToPoint,
        int cols,
        int rows,
        int screenWidth,
        int screenHeight,
        String fingerprint
) {
    public Point resolve(int mark, double offsetX, double offsetY) {
        Point center = markToPoint.get(mark);
        if (center == null) {
            throw new IllegalArgumentException("Unknown mark: " + mark);
        }

        double cellWidth = (double) screenWidth / cols;
        double cellHeight = (double) screenHeight / rows;

        // offsets are -0.5 to 0.5, where 0,0 is cell center
        offsetX = Math.max(-0.5, Math.min(0.5, offsetX));
        offsetY = Math.max(-0.5, Math.min(0.5, offsetY));

        int x = (int) Math.round(center.x + offsetX * cellWidth);
        int y = (int) Math.round(center.y + offsetY * cellHeight);

        // Clamp to screen bounds
        x = Math.max(0, Math.min(screenWidth - 1, x));
        y = Math.max(0, Math.min(screenHeight - 1, y));

        return new Point(x, y);
    }

    public byte[] toPng() {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(annotatedImage, "png", baos);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to encode image to PNG", e);
        }
    }

    public String toBase64Png() {
        return Base64.getEncoder().encodeToString(toPng());
    }

    public byte[] toJpeg(float quality) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            java.util.Iterator<javax.imageio.ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
            if (!writers.hasNext()) {
                throw new IllegalStateException("No JPEG writer found");
            }
            javax.imageio.ImageWriter writer = writers.next();
            try (javax.imageio.stream.ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                writer.setOutput(ios);
                javax.imageio.plugins.jpeg.JPEGImageWriteParam param = new javax.imageio.plugins.jpeg.JPEGImageWriteParam(null);
                param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(Math.max(0.0f, Math.min(1.0f, quality)));

                BufferedImage rgbImg = annotatedImage;
                if (annotatedImage.getType() != BufferedImage.TYPE_INT_RGB) {
                    rgbImg = new BufferedImage(annotatedImage.getWidth(), annotatedImage.getHeight(), BufferedImage.TYPE_INT_RGB);
                    java.awt.Graphics2D g = rgbImg.createGraphics();
                    g.drawImage(annotatedImage, 0, 0, null);
                    g.dispose();
                }

                writer.write(null, new javax.imageio.IIOImage(rgbImg, null, null), param);
            } finally {
                writer.dispose();
            }
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to encode image to JPEG", e);
        }
    }

    public String toBase64Jpeg(float quality) {
        return Base64.getEncoder().encodeToString(toJpeg(quality));
    }
}
