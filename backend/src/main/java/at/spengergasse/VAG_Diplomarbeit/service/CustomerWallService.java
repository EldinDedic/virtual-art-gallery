package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.CustomerWall;
import at.spengergasse.VAG_Diplomarbeit.repository.CustomerWallRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CustomerWallService {
    private final CustomerRepository customers;
    private final CustomerWallRepository walls;
    private final ImageService images;

    public record WallPhoto(BigDecimal heightCm, BigDecimal widthCm, byte[] photo) {}

    @Transactional
    public Optional<WallPhoto> load(long userId) {
        return walls.findById(lockedCustomerId(userId)).map(wall ->
                new WallPhoto(wall.getHeightCm(), wall.getWidthCm(), images.readWallPhoto(wall.getImageKey())));
    }

    @Transactional(rollbackFor = IOException.class)
    public void save(long userId, BigDecimal heightCm, BigDecimal widthCm, MultipartFile photo) throws IOException {
        long customerId = lockedCustomerId(userId);
        var wall = walls.findById(customerId).orElseGet(() -> new CustomerWall(customerId));
        var imageKey = wall.getImageKey();
        if (photo != null) {
            if (imageKey != null) images.deleteWallPhotoAfterCommit(imageKey);
            imageKey = images.saveWallPhoto(photo);
        }
        if (imageKey == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bitte ein Wandfoto auswählen.");
        }
        wall.update(heightCm, widthCm, imageKey);
        walls.save(wall);
    }

    @Transactional
    public void delete(long userId) {
        deleteForLockedCustomer(lockedCustomerId(userId));
    }

    public void deleteForLockedCustomer(long customerId) {
        walls.findById(customerId).ifPresent(wall -> {
            images.deleteWallPhotoAfterCommit(wall.getImageKey());
            walls.delete(wall);
        });
    }

    private long lockedCustomerId(long userId) {
        return customers.findLockedByUserId(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN)).getId();
    }
}
