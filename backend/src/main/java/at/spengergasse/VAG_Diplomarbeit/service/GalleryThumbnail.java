package at.spengergasse.VAG_Diplomarbeit.service;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class GalleryThumbnail {
    private static final int MAX_EDGE = 640;

    private GalleryThumbnail() {}

    static void writeIfSmaller(Path original, Path destination) throws IOException {
        try (var input = ImageIO.createImageInputStream(original.toFile())) {
            var reader = ImageIO.getImageReaders(input).next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int edge = Math.max(width, height);
                if (edge <= MAX_EDGE) return;

                double scale = (double) MAX_EDGE / edge;
                var preview = new BufferedImage(Math.max(1, (int) Math.round(width * scale)),
                        Math.max(1, (int) Math.round(height * scale)), BufferedImage.TYPE_INT_RGB);
                var graphics = preview.createGraphics();
                try {
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, preview.getWidth(), preview.getHeight());
                    graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                            RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    graphics.drawImage(reader.read(0), 0, 0, preview.getWidth(), preview.getHeight(), null);
                } finally {
                    graphics.dispose();
                }

                var encoded = new ByteArrayOutputStream();
                ImageIO.write(preview, "jpeg", encoded);
                if (encoded.size() < Files.size(original)) {
                    Files.createDirectories(destination.getParent());
                    Files.write(destination, encoded.toByteArray(), StandardOpenOption.CREATE_NEW);
                }
            } finally {
                reader.dispose();
            }
        }
    }
}
