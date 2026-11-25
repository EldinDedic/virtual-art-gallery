package at.spengergasse.VAG_Diplomarbeit.repository;


import at.spengergasse.VAG_Diplomarbeit.domain.Technique;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TechniqueRepository extends JpaRepository<Technique,Long> {

    Optional<Technique> findByName(String name);

    boolean existsByName(String name);
}
