package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.catalog.OriginalCatalogV8;
import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.AvailabilityStatus;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ByteArrayMultipartFile;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.NewsArticleRepository;
import at.spengergasse.VAG_Diplomarbeit.service.ImageService;
import at.spengergasse.VAG_Diplomarbeit.service.NewsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "vag.demo-data", havingValue = "true")
public class DemoDataInitializer implements CommandLineRunner {
    private static final String SYNTHETIC_BIO = "Fiktives Atelier der lokalen VAG-Demogalerie.";
    private static final String SYNTHETIC_DESCRIPTION = "Synthetisches Werk aus der VAG-Demogalerie.";
    private static final String ARTWORK_DESCRIPTION = "Kunstwerk aus der Virtual Art Gallery Beispielsammlung.";
    private static final List<String> ARTWORK_TITLES = List.of(
            "A North East Headland", "Blue Morning", "Church and Street",
            "The Invocation", "The Rise", "Snow in New York",
            "The House Of Parliament Sunset", "Study of the Shrub", "Simplon Pass",
            "New York", "Madison Square Snow", "Le Poilu - French Soldier Writing Home",
            "Melon and Lemon", "Docks East Boston", "Cordoba"
    );

    private final ArtistRepository artists;
    private final ArtworkRepository artworks;
    private final ImageRepository imageRepository;
    private final ImageService images;
    private final JdbcTemplate database;
    private final NewsArticleRepository newsRepository;
    private final NewsService news;

    @Value("${vag.demo-originals}")
    private Path originals;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(String... args) throws IOException {
        database.execute("SELECT pg_advisory_xact_lock(hashtext('vag.original-catalog'))");
        List<Artist> savedArtists = artists.findGalleryArtists();
        List<Artwork> savedArtworks = artworks.findAll();
        boolean empty = savedArtists.isEmpty() && savedArtworks.isEmpty();
        if (!empty && !isSyntheticCatalog(savedArtists, savedArtworks)) {
            return;
        }
        validateSources();
        for (int studio = 0; studio < 5; studio++) {
            int studioNumber = studio + 1;
            Artist artist = empty ? new Artist() : syntheticArtist(savedArtists, studioNumber);
            artist.setFirstname("Max " + studio);
            artist.setLastname("Mustermann " + studio);
            artist.setBio("Very exciting life");
            if (empty) artist.setBirthdate(LocalDate.of(1990, 1, studioNumber));
            ImageEntity portrait = empty ? new ImageEntity() : imageRepository.findById(artist.getImageId())
                    .orElseThrow();
            storeOriginal(portrait, "artist" + studio + ".png", "artist");
            artist.setImageEntity(portrait);
            artists.save(artist);

            for (int number = 0; number < 3; number++) {
                int index = studio * 3 + number;
                Artwork artwork = empty ? new Artwork() : syntheticArtwork(savedArtworks, studioNumber, number + 1);
                artwork.setTitle(ARTWORK_TITLES.get(index));
                artwork.setDescription(ARTWORK_DESCRIPTION);
                if (empty) {
                    artwork.setArtist(artist);
                    artwork.setSize("100x200");
                    artwork.setPrice(100);
                    artwork.setRentPrice(100);
                    artwork.setCreationDate("2025-01-01");
                    artwork.setAvailabilityStatus(AvailabilityStatus.BOTH);
                    artworks.save(artwork);
                }
                ImageEntity photo = empty ? new ImageEntity() : artwork.getImageEntity();
                if (empty) photo.setArtwork(artwork);
                storeOriginal(photo, index + ".png", "artwork");
                artwork.setImageEntity(photo);
            }
        }
        if (newsRepository.count() == 0) {
            news.save(null, new NewsService.Input("Kunstwerke der Virtual Art Gallery",
                    "Entdecke die Werke der lokalen VAG-Beispielsammlung.", true));
        }
        artworks.flush();
        if (!OriginalCatalogV8.enrich(database)) {
            throw new IllegalStateException("Das importierte Demo-Schema entspricht nicht dem Originalkatalog.");
        }
        log.info("Originalkatalog mit 15 Kunstwerkbildern und Museumsdaten übernommen.");
    }

    private boolean isSyntheticCatalog(List<Artist> savedArtists, List<Artwork> savedArtworks) {
        if (savedArtists.size() != 5 || savedArtworks.size() != ARTWORK_TITLES.size()) return false;
        for (int studio = 1; studio <= 5; studio++) {
            Artist artist = syntheticArtist(savedArtists, studio);
            if (artist == null || artist.getImageId() == null
                    || !SYNTHETIC_BIO.equals(artist.getBio())
                    || !LocalDate.of(1990, 1, studio).equals(artist.getBirthdate())) return false;
            for (int number = 1; number <= 3; number++) {
                Artwork artwork = syntheticArtwork(savedArtworks, studio, number);
                if (artwork == null || artwork.getImageEntity() == null || artwork.getArtist() == null
                        || !Objects.equals(artwork.getArtist().getArtistId(), artist.getArtistId())
                        || !SYNTHETIC_DESCRIPTION.equals(artwork.getDescription())) return false;
            }
        }
        return true;
    }

    private Artist syntheticArtist(List<Artist> savedArtists, int studio) {
        return savedArtists.stream().filter(artist -> "Demo".equals(artist.getFirstname())
                && ("Atelier " + studio).equals(artist.getLastname())).findFirst().orElse(null);
    }

    private Artwork syntheticArtwork(List<Artwork> savedArtworks, int studio, int number) {
        return savedArtworks.stream().filter(artwork -> ("Farbstudie " + studio + "." + number)
                .equals(artwork.getTitle())).findFirst().orElse(null);
    }

    private void validateSources() throws IOException {
        var filenames = new java.util.ArrayList<String>();
        IntStream.range(0, 5).forEach(index -> filenames.add("artist" + index + ".png"));
        IntStream.range(0, ARTWORK_TITLES.size()).forEach(index -> filenames.add(index + ".png"));
        for (String filename : filenames) {
            if (!Files.isRegularFile(originals.resolve(filename), LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Originaldatei fehlt. Zuerst scripts/Prepare-VAG-OriginalAssets.ps1 ausführen: " + filename);
            }
        }
    }

    private void storeOriginal(ImageEntity image, String filename, String prefix) throws IOException {
        Path path = originals.resolve(filename);
        // Prüfe die Dateigröße, bevor der lokale Seed die Datei in den Speicher liest.
        if (Files.size(path) > 5L * 1024 * 1024) throw new IOException("Originaldatei ist größer als 5 MB: " + filename);
        var file = new ByteArrayMultipartFile("image", filename, "image/png", Files.readAllBytes(path));
        image.setImgPath(Path.of(images.saveFile(file, prefix)).getFileName().toString());
        imageRepository.save(image);
    }
}
