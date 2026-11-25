package at.spengergasse.VAG_Diplomarbeit.controller;
import at.spengergasse.VAG_Diplomarbeit.service.*;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.*;
import at.spengergasse.VAG_Diplomarbeit.dto.newsletterDTO.subscriberDTO.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController @RequiredArgsConstructor
public class NewsletterController {
 private final NewsletterService newsletters;private final SubscriberService subscribers;
 @GetMapping("/api/admin/newsletters") Object list(){return newsletters.getAllNewsletters();}
 @PostMapping("/api/admin/newsletters") Object create(@ModelAttribute CreateNewsletterDto dto)throws Exception{return newsletters.createNewsletter(dto);}
 @PostMapping("/api/admin/newsletters/{id}/send") void send(@PathVariable Long id)throws Exception{subscribers.sendNewsToSubscribers(id);}
 @DeleteMapping("/api/admin/newsletters/{id}") void delete(@PathVariable Long id){newsletters.deleteNewsletter(id);}
 @PostMapping("/api/public/subscribe") void subscribe(@RequestBody CreateSubscriberDto dto){if(dto.getSubscriberEmail()==null||!at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(dto.getSubscriberEmail()))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST);subscribers.createSubscribe(dto);}
}
