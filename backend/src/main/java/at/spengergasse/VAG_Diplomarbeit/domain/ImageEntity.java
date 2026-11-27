package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class ImageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long imageId;

    private String imgPath;

    @ManyToOne
    @JoinColumn (name = "artwork_id")
    private Artwork artwork;

    @Column(name = "artwork_detail_image", nullable = false)
    private boolean artworkDetailImage;

    @Column(name = "original_filename", length = 255)
    private String originalFilename;

    @ManyToOne
    @JoinColumn (name = "newletter_id")
    private Newsletter newsletter;

    @OneToOne(mappedBy = "imageEntity")
    private Artist artist;
}
