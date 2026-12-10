package at.spengergasse.VAG_Diplomarbeit.domain;


import at.spengergasse.VAG_Diplomarbeit.repository.converter.AvailabilityStatusConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "artwork")
public class Artwork {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;
    private String description;
    private double price;
    private String creationDate;
    private double rentPrice;
    private String size;

    @Embedded
    private ArtworkDetails details;

    @OneToMany(mappedBy = "artwork")
    private List<OrderPosition> orderPositions ;

    @ManyToOne
    @JoinColumn (name ="artist_id")
    private Artist artist;

    @Column(length = 2)
    private AvailabilityStatus availabilityStatus;

    @Column(nullable = false)
    private boolean sold;

    //@OneToMany (mappedBy = "artwork", cascade = CascadeType.ALL, orphanRemoval = true)
    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn (name = "image_id")
    private ImageEntity imageEntity;
    //private List<ImageEntity> imageEntityList;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn(name = "gallery_thumbnail_id")
    private ImageEntity galleryThumbnail;

    @ManyToOne
    @JoinColumn(name = "technique_id")
    private Technique technique;

    /*public Artwork(Long id, String title, String description, double sellPrice){
        this.id = id;
        this.title = title;
        this.description = description;
        this.price = sellPrice;
    }*/
}

