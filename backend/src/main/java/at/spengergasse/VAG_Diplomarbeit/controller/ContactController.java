package at.spengergasse.VAG_Diplomarbeit.controller;
import lombok.RequiredArgsConstructor;
import at.spengergasse.VAG_Diplomarbeit.service.ImageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.mail.javamail.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@RestController @RequiredArgsConstructor
public class ContactController {
 private final JavaMailSender mail;
 private final ImageService imageService;
 @Value("${vag.news.email}") private String recipient;
 @PostMapping("/api/public/contact") void contact(@RequestParam String email,@RequestParam String message,@RequestParam(required=false) MultipartFile[] images)throws Exception{
 if(!at.spengergasse.VAG_Diplomarbeit.security.InputValidation.isEmailValid(email)||message.isBlank()||message.length()>800||(images!=null&&images.length>5))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
 var mime=mail.createMimeMessage();var helper=new MimeMessageHelper(mime,true,"UTF-8");helper.setFrom(recipient);helper.setTo(recipient);helper.setReplyTo(email);helper.setSubject("Kontaktanfrage Virtual Art Gallery");helper.setText(message,false);
 if(images!=null)for(int i=0;i<images.length;i++){var f=images[i];var type=imageService.validateUpload(f);helper.addAttachment("Bild-"+(i+1)+(MediaType.IMAGE_PNG.equals(type)?".png":".jpg"),f,type.toString());}
 mail.send(mime);
 }
}
