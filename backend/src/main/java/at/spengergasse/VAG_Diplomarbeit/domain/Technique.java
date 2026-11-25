package at.spengergasse.VAG_Diplomarbeit.domain;


import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "technique")
public class Technique {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long techniqueId;

    private String name;

    private String techniqueDescription;

    @OneToMany (mappedBy = "technique", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Material> materialList;

    @OneToMany(mappedBy = "technique")
    private List<Artwork> artworks;
}
