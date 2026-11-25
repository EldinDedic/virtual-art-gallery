package at.spengergasse.VAG_Diplomarbeit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
@ActiveProfiles("test")
@SpringBootTest @AutoConfigureMockMvc @Transactional
class GalleryIntegrationTests {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json;
 @Test void adminCanCreateEditAndReadArtistAndArtwork()throws Exception{
 var result=mvc.perform(post("/api/admin/artists").with(user("admin").roles("ADMIN")).param("firstname","Ada").param("lastname","Original").param("birthdate","1990-01-01").param("bio","Test" )).andExpect(status().isOk()).andReturn();
 String id=json.readTree(result.getResponse().getContentAsString()).get("artistId").asText();
 mvc.perform(put("/api/admin/artists/"+id).with(user("admin").roles("ADMIN")).param("firstname","Ada").param("lastname","Updated").param("birthdate","1990-01-01")).andExpect(status().isOk()).andExpect(jsonPath("$.firstname").value("Ada")).andExpect(jsonPath("$.lastname").value("Updated"));
 mvc.perform(post("/api/admin/artworks").with(user("admin").roles("ADMIN")).param("title","Testwerk").param("artistId",id).param("availabilityStatus","BOTH").param("price","50").param("rentPrice","5").param("createTechniqueDto.name","Öl").param("createTechniqueDto.createMaterialDtoList[0].name","Leinwand")).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Testwerk"));
 mvc.perform(get("/api/public/artists/"+id+"/artworks")).andExpect(status().isOk()).andExpect(jsonPath("$[0].title").value("Testwerk")).andExpect(jsonPath("$[0].responseTechniqueDto.name").value("Öl"));
 mvc.perform(delete("/api/admin/artists/"+id).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
 }
}

