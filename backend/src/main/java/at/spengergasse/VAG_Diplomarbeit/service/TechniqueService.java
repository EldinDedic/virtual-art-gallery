package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.CreateMaterialDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.MaterialDTO.ResponseMaterialDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.CreateTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.TechniqueDTO.ResponseTechniqueDto;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.domain.Material;
import at.spengergasse.VAG_Diplomarbeit.domain.Technique;
import at.spengergasse.VAG_Diplomarbeit.repository.TechniqueRepository;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class TechniqueService {


    private final TechniqueRepository techniqueRepository;



    public ResponseTechniqueDto createTechnique(CreateTechniqueDto createTechniqueDto){

        if (techniqueRepository.existsByName(createTechniqueDto.getName())) {

            Technique technique = HelpMethods.getEntityFromOptional(techniqueRepository.findByName(createTechniqueDto.getName()));

            Set<String> technMaterial = technique.getMaterialList().stream().map(Material::getName).collect(Collectors.toSet());
            Set<String> dtoMaterial = createTechniqueDto.getCreateMaterialDtoList().stream().map(CreateMaterialDto::getName).collect(Collectors.toSet());

            if (technMaterial.containsAll(dtoMaterial)) {

                return fromTechnEntityTODTO(technique);
            }else {
                return saveNewTechnique(createTechniqueDto);
            }

        } else {

            return saveNewTechnique(createTechniqueDto);
        }


    }

    public ResponseTechniqueDto saveNewTechnique(CreateTechniqueDto createTechniqueDto){
if(createTechniqueDto.getCreateMaterialDtoList()==null)createTechniqueDto.setCreateMaterialDtoList(java.util.List.of());
        Technique technique =Technique.builder()
                .name(createTechniqueDto.getName())
                .techniqueDescription(createTechniqueDto.getTechniqueDescription())
                .build();
        List<Material> materials = createTechniqueDto.getCreateMaterialDtoList().stream()
                .map(matDto -> Material.builder()
                        .name(matDto.getName())
                        .technique(technique)
                        .build())
                .collect(Collectors.toList());
        technique.setMaterialList(materials);
        techniqueRepository.save(technique);
        return fromTechnEntityTODTO(technique);
    }

    public List<ResponseTechniqueDto> getAllTechniques(){

        List<Technique> techniques =techniqueRepository.findAll();

        return techniques.stream().map(tec-> fromTechnEntityTODTO(tec)).collect(Collectors.toList());
    }

    public ResponseTechniqueDto getTechniqueWithMaterial (Long id){

        Technique technique=HelpMethods.getEntityFromOptional(techniqueRepository.findById(id));

      return fromTechnEntityTODTO(technique);
    }

    public ResponseTechniqueDto fromTechnEntityTODTO(Technique technique){

        return ResponseTechniqueDto.builder()
                .id(technique.getTechniqueId())
                .name(technique.getName())
                .techniqueDescription(technique.getTechniqueDescription())
                .responseMaterialDtos(technique.getMaterialList().stream()
                        .map(mat-> ResponseMaterialDto.builder()
                                .materialId(mat.getMaterialId())
                                .name(mat.getName())
                                .build()).collect(Collectors.toList()))
                .build();
    }

    public Technique fromTechDtoToEntity(ResponseTechniqueDto responseTechniqueDto){
        return Technique.builder()
                .techniqueId(responseTechniqueDto.getId())
                .name(responseTechniqueDto.getName())
                .techniqueDescription(responseTechniqueDto.getTechniqueDescription())
                .materialList(responseTechniqueDto.getResponseMaterialDtos().stream()
                        .map(matDto-> Material.builder()
                                .materialId(matDto.getMaterialId())
                                .name(matDto.getName())
                                .build()).collect(Collectors.toList()))
                .build();

    }

    private void Build() {
    }

}

