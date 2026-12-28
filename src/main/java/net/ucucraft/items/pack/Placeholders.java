package net.ucucraft.items.pack;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Simple 16×16 icons for items declared with a {@code placeholder} in config, so a new fish or
 * rod is recognisable before anyone paints it. Colors are hex strings: body, accent.
 */
final class Placeholders {

    private Placeholders() {
    }

    static BufferedImage draw(String shape, List<String> colors) {
        Color body = color(colors, 0, new Color(0x8A, 0x9B, 0xA8));
        Color accent = color(colors, 1, body.darker());
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        switch (shape == null ? "" : shape) {
            case "fish" -> fish(img, body, accent);
            case "rod" -> rod(img, body, accent, true);
            case "rod_cast" -> rod(img, body, accent, false);
            case "bait" -> bait(img, body, accent);
            case "bottle" -> bottle(img, body, accent);
            case "chart" -> chart(img, body, accent);
            default -> fill(img, 4, 4, 8, 8, body);
        }
        return img;
    }

    private static void fish(BufferedImage img, Color body, Color accent) {
        // Body: an ellipse from x 3 to 11, tail fan at the left, eye near the head.
        for (int x = 3; x <= 11; x++) {
            double t = (x - 7) / 4.5;
            int half = (int) Math.round(3.2 * Math.sqrt(Math.max(0, 1 - t * t)));
            for (int y = 8 - half; y <= 8 + half; y++) {
                img.setRGB(x, y, (y > 8 ? body.darker() : body).getRGB());
            }
        }
        for (int i = 0; i < 3; i++) {
            fill(img, 1 + i, 5 + i, 1, 7 - 2 * i, accent);
        }
        fill(img, 6, 5, 3, 1, accent);
        fill(img, 12, 8, 1, 1, body.darker());
        fill(img, 10, 7, 1, 1, Color.BLACK);
    }

    private static void rod(BufferedImage img, Color body, Color accent, boolean line) {
        for (int i = 0; i < 13; i++) {
            fill(img, 1 + i, 14 - i, 1, 1, i < 4 ? new Color(0x6B, 0x4A, 0x2B) : body);
        }
        fill(img, 3, 10, 3, 3, accent);
        for (int y = 2; line && y < 12; y++) {
            fill(img, 14, y, 1, 1, new Color(0xDD, 0xDD, 0xDD, 160));
        }
    }

    private static void bait(BufferedImage img, Color body, Color accent) {
        int[][] blob = {{5, 6}, {7, 5}, {9, 6}, {4, 8}, {6, 8}, {8, 8}, {10, 8}, {6, 10}, {8, 10}};
        for (int[] p : blob) {
            fill(img, p[0], p[1], 2, 2, body);
        }
        fill(img, 7, 7, 1, 1, accent);
        fill(img, 9, 9, 1, 1, accent);
    }

    private static void bottle(BufferedImage img, Color body, Color accent) {
        Color glass = new Color(body.getRed(), body.getGreen(), body.getBlue(), 170);
        fill(img, 4, 6, 8, 8, glass);
        fill(img, 6, 3, 4, 3, glass);
        fill(img, 6, 2, 4, 1, new Color(0x7A, 0x55, 0x30));
        fill(img, 6, 8, 4, 4, accent);
    }

    private static void chart(BufferedImage img, Color body, Color accent) {
        fill(img, 2, 3, 12, 10, body);
        fill(img, 2, 3, 12, 1, body.darker());
        fill(img, 2, 12, 12, 1, body.darker());
        for (int i = 0; i < 4; i++) {
            fill(img, 8 + i, 6 + i, 1, 1, accent);
            fill(img, 11 - i, 6 + i, 1, 1, accent);
        }
        fill(img, 4, 9, 1, 1, accent.darker());
        fill(img, 5, 8, 1, 1, accent.darker());
        fill(img, 6, 8, 1, 1, accent.darker());
    }

    private static void fill(BufferedImage img, int x, int y, int w, int h, Color color) {
        for (int yy = y; yy < y + h; yy++) {
            for (int xx = x; xx < x + w; xx++) {
                if (xx >= 0 && yy >= 0 && xx < 16 && yy < 16) {
                    img.setRGB(xx, yy, color.getRGB());
                }
            }
        }
    }

    private static Color color(List<String> colors, int index, Color fallback) {
        if (colors == null || colors.size() <= index) {
            return fallback;
        }
        try {
            return new Color(Integer.parseInt(colors.get(index).replace("#", ""), 16));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
