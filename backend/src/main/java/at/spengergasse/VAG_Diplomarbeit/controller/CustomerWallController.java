package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.security.CustomUserDetails;
import at.spengergasse.VAG_Diplomarbeit.service.CustomerWallService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;

@RestController
@RequestMapping("/api/customer/wall")
@RequiredArgsConstructor
public class CustomerWallController {
    private final CustomerWallService walls;

    public record WallForm(
            @NotNull @Positive @Digits(integer = 8, fraction = 6) BigDecimal heightCm,
            @NotNull @Positive @Digits(integer = 8, fraction = 6) BigDecimal widthCm,
            MultipartFile photo) {}

    @GetMapping
    ResponseEntity<byte[]> load(@AuthenticationPrincipal CustomUserDetails customer) {
        return walls.load(customer.getUserId()).map(wall -> ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .header("X-Wall-Height-Cm", wall.heightCm().toPlainString())
                .header("X-Wall-Width-Cm", wall.widthCm().toPlainString())
                .body(wall.photo())).orElseGet(() -> ResponseEntity.noContent()
                .cacheControl(CacheControl.noStore()).build());
    }

    @PutMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<Void> save(@AuthenticationPrincipal CustomUserDetails customer,
                              @Valid @ModelAttribute WallForm form) throws IOException {
        walls.save(customer.getUserId(), form.heightCm(), form.widthCm(), form.photo());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @DeleteMapping
    ResponseEntity<Void> delete(@AuthenticationPrincipal CustomUserDetails customer) {
        walls.delete(customer.getUserId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
