package com.agent.vision;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.Arrays;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class SetOfMarksAnnotator {
    private final int cols;
    private final int rows;
    private final int maxWidth;

    public static final int MIN_GRID = 2;
    public static final int MAX_GRID = 64;

    public SetOfMarksAnnotator(String gridStr, int maxWidth) {
        int[] grid = parseGrid(gridStr);
        this.cols = grid[0];
        this.rows = grid[1];
        this.maxWidth = maxWidth;
    }

    /**
     * Parses "COLSxROWS" (case-insensitive, e.g. "16x9") and checks each side is 2-64.
     *
     * @return {cols, rows}
     * @throws IllegalArgumentException with a user-readable message if the value is invalid
     */
    public static int[] parseGrid(String gridStr) {
        String g = gridStr == null ? "" : gridStr.trim().toLowerCase();
        if (!g.matches("\\d{1,3}x\\d{1,3}")) {
            throw new IllegalArgumentException("Invalid grid '" + gridStr + "'. Expected COLSxROWS, for example 16x9.");
        }
        String[] parts = g.split("x");
        int cols = Integer.parseInt(parts[0]);
        int rows = Integer.parseInt(parts[1]);
        if (cols < MIN_GRID || rows < MIN_GRID || cols > MAX_GRID || rows > MAX_GRID) {
            throw new IllegalArgumentException("Grid columns and rows must be between " + MIN_GRID + " and " + MAX_GRID + ", got: " + gridStr);
        }
        return new int[]{cols, rows};
    }

    public AnnotatedFrame annotate(BufferedImage original) {
        int originalWidth = original.getWidth();
        int originalHeight = original.getHeight();

        // 1. Compute fingerprint on heavily downsampled image (e.g. 32x18 grayscale)
        String fingerprint = computeFingerprint(original);

        // 2. Downscale original image if needed
        int targetWidth = originalWidth;
        int targetHeight = originalHeight;
        if (originalWidth > maxWidth) {
            targetWidth = maxWidth;
            targetHeight = (int) ((double) originalHeight / originalWidth * maxWidth);
        }

        BufferedImage scaledImage = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D g2dScaled = scaledImage.createGraphics();
        g2dScaled.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2dScaled.drawImage(original, 0, 0, targetWidth, targetHeight, null);
        g2dScaled.dispose();

        // 3. Draw grid and marks on the scaled image
        Graphics2D g2d = scaledImage.createGraphics();
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        double cellWidth = (double) targetWidth / cols;
        double cellHeight = (double) targetHeight / rows;

        // Draw grid lines
        g2d.setColor(new Color(255, 0, 0, 100)); // semi-transparent red
        g2d.setStroke(new BasicStroke(1.0f));
        for (int c = 1; c < cols; c++) {
            int x = (int) (c * cellWidth);
            g2d.drawLine(x, 0, x, targetHeight);
        }
        for (int r = 1; r < rows; r++) {
            int y = (int) (r * cellHeight);
            g2d.drawLine(0, y, targetWidth, y);
        }

        // Compute real logical coordinates for the centers
        Map<Integer, Point> markToPoint = new HashMap<>();
        double realCellWidth = (double) originalWidth / cols;
        double realCellHeight = (double) originalHeight / rows;

        Font font = new Font("SansSerif", Font.BOLD, 12);
        g2d.setFont(font);
        FontMetrics fm = g2d.getFontMetrics();

        int mark = 1;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                // Compute and store center in real logical coordinates
                int realCenterX = (int) (c * realCellWidth + realCellWidth / 2);
                int realCenterY = (int) (r * realCellHeight + realCellHeight / 2);
                markToPoint.put(mark, new Point(realCenterX, realCenterY));

                // Draw label in the top-left of the scaled cell
                int scaledCellX = (int) (c * cellWidth);
                int scaledCellY = (int) (r * cellHeight);

                String text = String.valueOf(mark);
                int textWidth = fm.stringWidth(text);
                int textHeight = fm.getAscent();

                int padding = 2;
                int boxWidth = textWidth + padding * 2;
                int boxHeight = textHeight + padding * 2;

                // Box top-left, slightly offset from grid intersection
                int boxX = scaledCellX + 2;
                int boxY = scaledCellY + 2;

                g2d.setColor(new Color(0, 0, 0, 200)); // dark rounded box
                g2d.fillRoundRect(boxX, boxY, boxWidth, boxHeight, 4, 4);

                g2d.setColor(Color.WHITE);
                g2d.drawString(text, boxX + padding, boxY + padding + fm.getAscent() - 1);

                mark++;
            }
        }
        g2d.dispose();

        return new AnnotatedFrame(scaledImage, markToPoint, cols, rows, originalWidth, originalHeight, fingerprint);
    }

    private String computeFingerprint(BufferedImage original) {
        int w = 32;
        int h = 18;
        BufferedImage thumb = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = thumb.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(original, 0, 0, w, h, null);
        g.dispose();

        byte[] pixels = ((java.awt.image.DataBufferByte) thumb.getRaster().getDataBuffer()).getData();
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(pixels);
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
