package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.Technique;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface TechniqueRepository extends JpaRepository<Technique,Long> {

    interface GalleryMaterial {
        Long getTechniqueId();
        Long getMaterialId();
        String getName();
    }

    @Query("""
            select m.technique.techniqueId as techniqueId, m.materialId as materialId, m.name as name
            from Material m where m.technique.techniqueId in :techniqueIds order by m.materialId
            """)
    List<GalleryMaterial> findGalleryMaterials(Set<Long> techniqueIds);

    Optional<Technique> findByName(String name);

    boolean existsByName(String name);
}
