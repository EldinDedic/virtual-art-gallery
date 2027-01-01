package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.Newsletter;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.LinkOption;
import java.util.Arrays;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ImageService {


    private final ImageRepository imageRepository;

    @Value("${mim.directory.images}")
    private String uploadDirectoryrelativ;

    public ImageEntity getPureImage(Long imageId) {
        return imageRepository.findById(imageId).orElseThrow(RuntimeException::new);
    }

    public String getPathImage(Long imageId) {
        return getPureImage(imageId).getImgPath();
    }

    public byte[] takeImage(Long imageId) throws IOException {
        try (var stream = resolveImage(getPathImage(imageId)).getInputStream()) {
            return stream.readAllBytes();
        }
    }

    private static final java.util.regex.Pattern STORED_IMAGE = java.util.regex.Pattern.compile(
            "(?:artwork|artist|newsletter)_[0-9a-f-]{36}\\.image");
    private static final int MAX_PIXELS = 16_000_000;
    private static final int MAX_UPLOAD_MIB = 5;
    private static final int MAX_ARTWORK_UPLOAD_MIB = 10;
    private static final long MAX_GALLERY_THUMBNAIL_BYTES = 100_000;
    private static final Set<String> PLACEHOLDER_NAMES = Set.of("default-image.png", "logo.png", "VAG_LOGO.png");

    public record GalleryImage(Resource resource, MediaType type, String etag) {}

    public GalleryImage publicGalleryImage(long id, boolean preview) throws IOException {
        String storedPath = imageRepository.findGalleryImagePath(id)
                .orElseThrow(() -> new IOException("Image is unavailable"));
        Resource image = resolveImage(storedPath);
        if (preview && image instanceof FileSystemResource file) {
            Path thumbnail = thumbnailPath(file.getFile().toPath());
            if (Files.isRegularFile(thumbnail, LinkOption.NOFOLLOW_LINKS)) {
                image = new FileSystemResource(thumbnail);
            }
        }
        byte[] prefix;
        try (var input = image.getInputStream()) {
            prefix = input.readNBytes(8);
        }
        if (prefix.length < 8) throw new IOException("Invalid image format");
        MediaType type;
        if ((prefix[0] & 0xff) == 0xff && (prefix[1] & 0xff) == 0xd8 && (prefix[2] & 0xff) == 0xff) {
            type = MediaType.IMAGE_JPEG;
        } else if (Arrays.equals(prefix, new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})) {
            type = MediaType.IMAGE_PNG;
        } else {
            throw new IOException("Invalid image format");
        }
        return new GalleryImage(image, type, "\"" + image.getFilename() + "\"");
    }

    private Resource resolveImage(String storedPath) throws IOException {
        if (storedPath == null) throw new IOException("Invalid image reference");
        String name = imageName(storedPath);
        if (storedPath.matches("sample-[1-8][.]png")) {
            return new ClassPathResource("samples/" + storedPath);
        }
        if (PLACEHOLDER_NAMES.contains(name)) {
            return new ClassPathResource("static/vag-assets/artwork-placeholder.png");
        }
        Path image = storedImage(name);
        if (!Files.isRegularFile(image, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Image is unavailable");
        return new FileSystemResource(image);
    }

    boolean isPlaceholderImage(String storedPath) {
        return storedPath == null || PLACEHOLDER_NAMES.contains(imageName(storedPath));
    }

    private String imageName(String storedPath) {
        String portable = storedPath.replace('\\', '/');
        return portable.substring(portable.lastIndexOf('/') + 1);
    }

    private Path storedImage(String name) throws IOException {
        if (!STORED_IMAGE.matcher(name).matches()) throw new IOException("Invalid image reference");
        return Paths.get(uploadDirectoryrelativ).toAbsolutePath().normalize().resolve(name);
    }

    public MediaType validateUpload(MultipartFile file) {
        return validateUpload(file, MAX_UPLOAD_MIB);
    }

    private MediaType validateUpload(MultipartFile file, int maxMib) {
        return decodeUpload(file, maxMib).type();
    }

    private record DecodedImage(MediaType type, BufferedImage image) {}

    private DecodedImage decodeUpload(MultipartFile file, int maxMib) {
        if (file == null || file.isEmpty() || file.getSize() > maxMib * 1024L * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Das Bild ist leer oder größer als " + maxMib + " MiB.");
        }
        try (var input = file.getInputStream(); var image = ImageIO.createImageInputStream(input)) {
            if (image == null) throw new IOException("Missing image stream");
            var readers = ImageIO.getImageReaders(image);
            if (!readers.hasNext()) throw new IOException("Unsupported image format");
            var reader = readers.next();
            try {
                reader.setInput(image, true, true);
                var format = reader.getFormatName();
                if ((!format.equalsIgnoreCase("JPEG") && !format.equalsIgnoreCase("PNG"))
                        || (long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new IOException("Image format or dimensions are not allowed");
                }
                var type = format.equalsIgnoreCase("PNG") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
                return new DecodedImage(type, reader.read(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException invalidImage) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Erlaubt sind gültige JPEG- oder PNG-Bilder bis 16 Megapixel.");
        }
    }


    public UUID saveWallPhoto(MultipartFile file) throws IOException {
        var source = decodeUpload(file, MAX_UPLOAD_MIB).image();
        double scale = Math.min(1, 1920.0 / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        // Encode pixels only. Private uploads must not retain EXIF or location metadata.
        var photo = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = photo.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, width, height, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        var key = UUID.randomUUID();
        var path = wallPhotoPath(key);
        Files.createDirectories(path.getParent());
        var output = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW);
        try (output) {
            if (!ImageIO.write(photo, "jpeg", output)) throw new IOException("JPEG encoder unavailable");
        } catch (IOException | RuntimeException error) {
            deleteQuietly(path);
            throw error;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) deleteQuietly(path);
            }
        });
        return key;
    }

    public byte[] readWallPhoto(UUID key) {
        var path = wallPhotoPath(key);
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Missing wall photo");
            return Files.readAllBytes(path);
        } catch (IOException error) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Das Wandfoto ist derzeit nicht verfügbar.");
        }
    }

    public void deleteWallPhotoAfterCommit(UUID key) {
        var path = wallPhotoPath(key);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() { deleteQuietly(path); }
        });
    }

    private Path wallPhotoPath(UUID key) {
        return Paths.get(uploadDirectoryrelativ).toAbsolutePath().normalize()
                .resolve("private-walls").resolve(key + ".jpg");
    }

    public ImageEntity saveNewImagePathForArtwork(String imagePath, Artwork artwork){
        return saveNewImagePathForArtwork(imagePath, artwork, false);
    }

    ImageEntity saveNewImagePathForArtwork(String imagePath, Artwork artwork, boolean artworkDetailImage) {
        ImageEntity imageEntity = new ImageEntity();
        imageEntity.setImgPath(imagePath);
        imageEntity.setArtwork(artwork);
        imageEntity.setArtworkDetailImage(artworkDetailImage);
        imageRepository.save(imageEntity);
        return imageEntity;
    }

    ImageEntity saveArtworkUpload(MultipartFile file, Artwork artwork) throws IOException {
        var image = saveNewImagePathForArtwork(saveFile(file, "artwork", true, MAX_ARTWORK_UPLOAD_MIB), artwork, true);
        String filename = file.getOriginalFilename();
        if (filename != null) {
            String name = imageName(filename).replaceAll("[\\p{Cntrl}\\p{Cf}]", "").strip();
            if (!name.isEmpty() && !name.equals(".") && !name.equals("..") && name.length() <= 255) {
                image.setOriginalFilename(name);
            }
        }
        return image;
    }
    public ImageEntity saveNewImagePathForNewsletter(String imagePath, Newsletter newsletter){
        ImageEntity imageEntity = new ImageEntity();
        imageEntity.setImgPath(imagePath);
        imageEntity.setNewsletter(newsletter);
        imageRepository.save(imageEntity);
        return imageEntity;
    }
    public ImageEntity saveNewImagePathForAritst(String imagePath, Artist artist){
        ImageEntity imageEntity = new ImageEntity();
        imageEntity.setImgPath(imagePath);
        imageEntity.setArtist(artist);
        imageRepository.save(imageEntity);
        return imageEntity;
    }

    ImageEntity saveGalleryThumbnail(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_GALLERY_THUMBNAIL_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Das Galeriebild muss zwischen 1 Byte und 100 kB groß sein.");
        }
        var image = new ImageEntity();
        image.setImgPath(saveFile(file, "artwork", false, MAX_UPLOAD_MIB));
        return imageRepository.save(image);
    }

    public String saveFile(MultipartFile file, String prefix) throws IOException {
        return saveFile(file, prefix, !"newsletter".equals(prefix), MAX_UPLOAD_MIB);
    }

    private String saveFile(MultipartFile file, String prefix, boolean createPreview, int maxMib) throws IOException {
        validateUpload(file, maxMib);
        String fileName = prefix + "_" + java.util.UUID.randomUUID() + ".image";
        Path filePath = storedImage(fileName);
        Files.createDirectories(filePath.getParent());
        Path thumbnail = thumbnailPath(filePath);
        try {
            try (var input = file.getInputStream()) {
                Files.copy(input, filePath);
            }
            if (createPreview) {
                GalleryThumbnail.writeIfSmaller(filePath, thumbnail);
            }
        } catch (IOException | RuntimeException error) {
            deleteQuietly(thumbnail);
            deleteQuietly(filePath);
            throw error;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        deleteQuietly(thumbnail);
                        deleteQuietly(filePath);
                    }
                }
            });
        }
        return filePath.toString();
    }

    public void deleteImage(Long imageId) {

        ImageEntity imageEntity= HelpMethods.getEntityFromOptional(imageRepository.findById(imageId));
        deleteStoredFileAfterCommit(imageEntity.getImgPath());
        imageRepository.delete(imageEntity);
    }

    public void deleteStoredFileAfterCommit(String storedPath) {
        try {
            if (!(resolveImage(storedPath) instanceof FileSystemResource file)) return;
            var path = file.getFile().toPath();
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() {
                        deleteQuietly(thumbnailPath(path));
                        deleteQuietly(path);
                    }
                });
            }
        } catch (IOException missingImage) {
            // No stored file needs to be removed.
        }
    }

    private Path thumbnailPath(Path original) {
        return original.getParent().resolve("thumbnails").resolve(original.getFileName() + ".jpg");
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException error) {
            org.slf4j.LoggerFactory.getLogger(ImageService.class).warn("Eine lokale Bilddatei konnte nicht bereinigt werden.");
        }
    }

    public boolean isImageSame(MultipartFile newImage, byte[] existingImageBytes) throws IOException {
        if (existingImageBytes == null || newImage == null || newImage.isEmpty()) {
            return false;
        }

        byte[] newImageBytes = newImage.getBytes();
        return Arrays.equals(newImageBytes, existingImageBytes);
    }
}
