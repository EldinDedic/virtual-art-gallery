package at.spengergasse.VAG_Diplomarbeit.controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.Map;
@RestController
public class SessionController {
 @GetMapping("/api/me") Object me(Authentication a){return Map.of("username",a.getName(),"roles",a.getAuthorities());}
}
