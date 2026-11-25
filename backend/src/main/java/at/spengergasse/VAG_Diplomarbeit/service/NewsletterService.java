package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.CreateImageDto;
import at.spengergasse.VAG_Diplomarbeit.dto.ArtworkDTOs.imageDTO.ResponseImageDto;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.CreateNewsletterDto;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.ResponseNewsletterDto;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.Newsletter;
import at.spengergasse.VAG_Diplomarbeit.repository.NewsletterRepository;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;

import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class NewsletterService {

    private final NewsletterRepository newsletterRepository;
    private final ImageService imageService;
    private final SubscriberService subscriberService;

    public ResponseNewsletterDto createNewsletter(CreateNewsletterDto createNewsletterDto) throws IOException {

        String defaultImagePath = "/path/to/default/image.jpg";
        Newsletter newsletter= Newsletter.builder()
                .titel(createNewsletterDto.getTitel())
                .description(createNewsletterDto.getDescription())
                .build();

        newsletterRepository.save(newsletter);
        List<ImageEntity> imageEntities = new ArrayList<>();
        if (createNewsletterDto.getImageDtoList() != null && !createNewsletterDto.getImageDtoList().isEmpty()) {
            for (CreateImageDto imageDto : createNewsletterDto.getImageDtoList()) {
                String imagePath;
                if (imageDto.getImage() != null && !imageDto.getImage().isEmpty()) {
                    imagePath = imageService.saveFile(imageDto.getImage(), "newsletter");
                } else {
                    imagePath = defaultImagePath;
                }

                ImageEntity imageEntity = imageService.saveNewImagePathForNewsletter(imagePath, newsletter);
                //imageEntity.setArtwork(artwork);
                imageEntities.add(imageEntity);
            }
        }
        newsletter.setImageEntityList(imageEntities);
        newsletterRepository.save(newsletter);
        //subscriberService.sendNewsToSubscribers(newsletter);
        return fromEntityToDTO(newsletter);
    }


    public List<ResponseNewsletterDto> getAllNewsletters(){

        List<Newsletter> newsletterList=newsletterRepository.findAll();
        if (newsletterList==null){
            return new ArrayList<>();
        }



        return newsletterList.stream().map(newletter ->fromEntityToDTO(newletter)).collect(Collectors.toList());
    }

    public ResponseNewsletterDto getNewsletter(Long newsletterId) {

        return fromEntityToDTO(HelpMethods.getEntityFromOptional(newsletterRepository.findById(newsletterId)));
    }


    public ResponseNewsletterDto fromEntityToDTO(Newsletter newsletter){
        if (newsletter ==null){
            return null;
        }
        ResponseNewsletterDto responseNewsletterDto=ResponseNewsletterDto.builder()
                .id(newsletter.getNewsletterId())
                .titel(newsletter.getTitel())
                .description(newsletter.getDescription())
                .build();

        List<ResponseImageDto> imageDtoList = newsletter.getImageEntityList().stream()
                .map(imageEntity -> {
                    try {
                        return ResponseImageDto.builder()
                                .imageId(imageEntity.getImageId())
                                .image(imageService.takeImage(imageEntity.getImageId()))
                                .build();
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                })
                .collect(Collectors.toList());

        responseNewsletterDto.setResponseImageDtos(imageDtoList);
        return responseNewsletterDto;
    }
    public HttpStatus deleteNewsletter (Long id)  {



        try {
            Newsletter newsletter= HelpMethods.getEntityFromOptional(newsletterRepository.findById(id));


            for (ImageEntity imageEntity : newsletter.getImageEntityList()){

                if (imageEntity !=null){

                    imageService.deleteImage(imageEntity.getImageId());
                }

            }

            newsletterRepository.deleteById(id);

        }catch (Exception e){
            throw new IllegalArgumentException("delete failed");
            //throw EntityDeletionException.entityDeletionException("test");
        }

        return HttpStatus.OK;




    }
}
