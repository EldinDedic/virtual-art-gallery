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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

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
        ImageEntity imageEntity = imageRepository.findById(imageId).orElseThrow(RuntimeException::new);
        File fileImage = new File(imageEntity.getImgPath());

        if(fileImage.isFile())return Files.readAllBytes(fileImage.toPath());
        String filename=imageEntity.getImgPath().replace((char)92,'/');filename=filename.substring(filename.lastIndexOf('/')+1);
        Path portable=Paths.get(uploadDirectoryrelativ).resolve(filename);if(Files.isRegularFile(portable))return Files.readAllBytes(portable);
        try(var in=new org.springframework.core.io.ClassPathResource("static/icons/"+filename).getInputStream()){return in.readAllBytes();}
    }

    public ImageEntity saveNewImagePathForArtwork(String imagePath, Artwork artwork){
        ImageEntity imageEntity = new ImageEntity();
        imageEntity.setImgPath(imagePath);
        imageEntity.setArtwork(artwork);
        imageRepository.save(imageEntity);
        return imageEntity;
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

    public String saveFile(MultipartFile file, String prefix) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Datei ist leer oder null");
        }

        String directoryPath = Paths.get(uploadDirectoryrelativ).toAbsolutePath().normalize().toString();
        Files.createDirectories(Paths.get(directoryPath));

        String fileName = prefix + "_" + java.util.UUID.randomUUID() + ".image";
        Path filePath = Paths.get(directoryPath, fileName);

        Files.copy(file.getInputStream(), filePath, StandardCopyOption.REPLACE_EXISTING);

        return filePath.toString();
    }

    public void deleteImage(Long imageId) {

        ImageEntity imageEntity= HelpMethods.getEntityFromOptional(imageRepository.findById(imageId));
        String imagePath = imageEntity.getImgPath();
        File file = new File(imagePath);
        if (file.toPath().toAbsolutePath().normalize().startsWith(Paths.get(uploadDirectoryrelativ).toAbsolutePath().normalize()) && file.exists()) {
            file.delete();
        }

        imageRepository.delete(imageEntity);
    }

    public  boolean isImageSame(MultipartFile newImage, byte[] existingImageBytes) throws IOException {
        if (existingImageBytes == null || newImage == null || newImage.isEmpty()) {
            return false;
        }

        byte[] newImageBytes = newImage.getBytes();
        return Arrays.equals(newImageBytes, existingImageBytes);
    }
}



