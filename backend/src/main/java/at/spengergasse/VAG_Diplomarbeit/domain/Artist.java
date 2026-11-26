package at.spengergasse.VAG_Diplomarbeit.domain;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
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
@Table(name = "artist")
public class Artist {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long artistId;

    private String firstname;

    private String lastname;

    private LocalDate birthdate;

    private String phoneNumber;

    private String bio;

    @Embedded
    @Builder.Default
    private ArtistProfile profile = new ArtistProfile();


    @OneToMany (mappedBy = "artist", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    private List<Artwork> artworkList;

//    @ManyToOne
//    @JoinColumn (name = "adress_id")
    @ManyToOne(cascade = {CascadeType.PERSIST, CascadeType.MERGE})
    @JoinColumn(name = "address", foreignKey = @ForeignKey(name = "FK_artists_2_addresses"))
    private Address address;

    @OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @JoinColumn (name = "image_id")
    private ImageEntity imageEntity;

    public String getImageEntity() {
        return imageEntity == null ? null : imageEntity.getImgPath();
    }

    public Long getImageId() {
        return imageEntity == null ? null : imageEntity.getImageId();
    }

    /*public Artist(Long artistId, String firstname, String lastname, LocalDate birthdate, String phoneNumber, String bio, ImageEntity imageEntity) {
        this.artistId = artistId;
        this.firstname = firstname;
        this.lastname = lastname;
        this.birthdate = birthdate;
        this.phoneNumber = phoneNumber;
        this.bio = bio;
        this.imageEntity = imageEntity;
    }*/

    /*public String getImagePath(){
        return getImageEntity().getImgPath();
    }*/

    public String toString(){
        return getArtistId()+";"+ getFirstname()
                +";"+getLastname()+";"+getBirthdate()+";"+getPhoneNumber()+";"+getBio()+";"+getImageEntity();
    }
}
