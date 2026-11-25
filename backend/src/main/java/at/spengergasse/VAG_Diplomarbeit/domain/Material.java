package at.spengergasse.VAG_Diplomarbeit.domain;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@Table(name = "material")
public class Material {

    @Id
    @GeneratedValue (strategy = GenerationType.IDENTITY)
    private Long materialId;

    private String name;

    @ManyToOne
    @JoinColumn(name="techniqueId")
    private Technique technique;
}
