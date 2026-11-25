package at.spengergasse.VAG_Diplomarbeit.service;


import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.subscriberDTO.CreateSubscriberDto;
import at.spengergasse.VAG_Diplomarbeit.repository.NewsletterRepository;
import at.spengergasse.VAG_Diplomarbeit.service.helpMethode.HelpMethods;
import at.spengergasse.VAG_Diplomarbeit.service.mails.MailService;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.domain.Newsletter;
import at.spengergasse.VAG_Diplomarbeit.domain.Subscriber;
import at.spengergasse.VAG_Diplomarbeit.repository.SubscriberRepository;

import jakarta.mail.MessagingException;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
public class SubscriberService {

    private final SubscriberRepository subscriberRepository;
    private final MailService mailService;
    private final NewsletterRepository newsletterRepository;

    public boolean createSubscribe(CreateSubscriberDto createSubscriberDto){
        String email = createSubscriberDto.getSubscriberEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (subscriberRepository.existsBySubscriberEmailIgnoreCase(email)) return true;
        Subscriber subscriber= Subscriber.builder()
                .subscriberEmail(email)
                .subscribedAt(LocalDate.now())
                .isActive(true)
                .build();

        subscriberRepository.save(subscriber);
        return true;
    }


    public boolean sendNewsToSubscribers(Long newsletterId) throws MessagingException {
        Newsletter newsletter = HelpMethods.getEntityFromOptional(newsletterRepository.findById(newsletterId));
        List<Subscriber> subscribers=subscriberRepository.findAll();

        for (Subscriber subscriber: subscribers){
            if (!subscriber.isActive()) continue;
            List<String> imagePathList = newsletter.getImageEntityList().stream().map(ImageEntity::getImgPath).collect(Collectors.toList());
            mailService.sendSimpleMail(subscriber.getSubscriberEmail(), newsletter.getTitel(), newsletter.getDescription(),imagePathList);
        }

        return true;
    }
}
