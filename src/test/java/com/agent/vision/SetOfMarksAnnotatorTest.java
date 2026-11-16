package com.agent.vision;

import org.junit.jupiter.api.Test;
import java.awt.Point;
import java.awt.image.BufferedImage;
import static org.junit.jupiter.api.Assertions.*;

public class SetOfMarksAnnotatorTest {

    @Test
    public void testGridMappingAndClamping() {
        // Mock a 1920x1080 screen with 16x9 grid
        // Cell width = 1920/16 = 120, cell height = 1080/9 = 120
        BufferedImage img = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
        SetOfMarksAnnotator annotator = new SetOfMarksAnnotator("16x9", 1280);
        AnnotatedFrame frame = annotator.annotate(img);
        
        assertEquals(16, frame.cols());
        assertEquals(9, frame.rows());
        
        // Mark 1 (top-left cell): center should be (60, 60)
        Point p1 = frame.resolve(1, 0, 0);
        assertEquals(60, p1.x);
        assertEquals(60, p1.y);
        
        // Mark 1 with offset -0.5, -0.5 (top-left corner of the cell, clamped)
        Point p1TopLeft = frame.resolve(1, -0.5, -0.5);
        assertEquals(0, p1TopLeft.x);
        assertEquals(0, p1TopLeft.y);
        
        // Mark 1 with offset 0.5, 0.5 (bottom-right corner of the cell)
        Point p1BotRight = frame.resolve(1, 0.5, 0.5);
        assertEquals(120, p1BotRight.x);
        assertEquals(120, p1BotRight.y);
        
        // Mark 16 (top-right cell): center (1860, 60)
        Point p16 = frame.resolve(16, 0, 0);
        assertEquals(1860, p16.x);
        assertEquals(60, p16.y);
        
        // Mark 16 with offset 0.5, 0 (clamped to right edge)
        Point p16RightEdge = frame.resolve(16, 0.5, 0);
        assertEquals(1919, p16RightEdge.x); // clamped to width - 1
        assertEquals(60, p16RightEdge.y);
        
        // Last mark (144): bottom-right cell center (1860, 1020)
        Point pLast = frame.resolve(144, 0, 0);
        assertEquals(1860, pLast.x);
        assertEquals(1020, pLast.y);
        
        // Last mark with offset 1.0, 1.0 (clamped to bottom-right screen corner)
        Point pLastBotRight = frame.resolve(144, 1.0, 1.0);
        assertEquals(1919, pLastBotRight.x);
        assertEquals(1079, pLastBotRight.y);
        
        // Unknown mark
        assertThrows(IllegalArgumentException.class, () -> frame.resolve(999, 0, 0));
    }
}
