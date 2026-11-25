package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtistDTOs.CreateArtistDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.CreateArtworkDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ByteArrayMultipartFile;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.NewsArticleRepository;
import at.spengergasse.VAG_Diplomarbeit.service.NewsService;
import at.spengergasse.VAG_Diplomarbeit.service.ArtistService;
import at.spengergasse.VAG_Diplomarbeit.service.ArtworkService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "vag.demo-data", havingValue = "true")
public class DemoDataInitializer implements CommandLineRunner {
    private final ArtistService artists;
    private final ArtworkService artworks;
    private final ArtistRepository artistRepository;
    private final ArtworkRepository artworkRepository;
    private final NewsArticleRepository newsRepository;
    private final NewsService news;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(String... args) throws IOException {
        if (artistRepository.count() != 0 || artworkRepository.count() != 0) {
            return;
        }
        if (newsRepository.count() == 0) {
            news.save(null, new NewsService.Input("Farbstudien in der Demogalerie",
                    "Entdecke fiktive Ateliers und ihre digital erzeugten Werke.", true));
        }

        for (int artistNumber = 1; artistNumber <= 5; artistNumber++) {
            var artist = artists.createArtist(CreateArtistDto.builder()
                    .firstname("Demo")
                    .lastname("Atelier " + artistNumber)
                    .birthdate(LocalDate.of(1990, 1, artistNumber))
                    .bio("Fiktives Atelier der lokalen VAG-Demogalerie.")
                    .createImageDto(demoImage(artistNumber * 19))
                    .build());

            for (int artworkNumber = 1; artworkNumber <= 3; artworkNumber++) {
                artworks.createArtwork(CreateArtworkDto.builder()
                        .title("Farbstudie " + artistNumber + "." + artworkNumber)
                        .description("Synthetisches Werk aus der VAG-Demogalerie.")
                        .price(100 + 25 * artworkNumber)
                        .rentPrice(10 + 5 * artworkNumber)
                        .size("100 × 80 cm")
                        .creationDate("2025-01-01")
                        .availabilityStatus(AvailabilityStatus.BOTH)
                        .artistId(artist.getArtistId())
                        .createImageDto(demoImage(artistNumber * 31 + artworkNumber * 7))
                        .build());
            }
        }
    }

    private CreateImageDto demoImage(int seed) throws IOException {
        var image = new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            var background = Color.getHSBColor((seed % 180) / 180f, 0.68f, 0.86f);
            var accent = Color.getHSBColor((seed % 180 + 55) / 180f, 0.45f, 0.93f);
            graphics.setPaint(new GradientPaint(0, 0, background, 640, 480, accent));
            graphics.fillRect(0, 0, 640, 480);
            graphics.setColor(new Color(27, 34, 44));
            graphics.fillOval(80 + seed % 130, 80, 310, 310);
            graphics.setColor(accent);
            graphics.fillRect(360, 120 + seed % 160, 180, 65);
        } finally {
            graphics.dispose();
        }
        var output = new ByteArrayOutputStream();
        ImageIO.write(image, "jpeg", output);
        var file = new ByteArrayMultipartFile("image", "demo.jpg", "image/jpeg", output.toByteArray());
        return CreateImageDto.builder().image(file).build();
    }
}
