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

 @Test void publicImagesUseCacheAndInvalidUploadsAreRejected() throws Exception {
   var output = new java.io.ByteArrayOutputStream();
   javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB), "png", output);
   var valid = new org.springframework.mock.web.MockMultipartFile("createImageDto.image", "fixture.png", "image/png", output.toByteArray());
   var created = mvc.perform(multipart("/api/admin/artists").file(valid).with(user("editor").roles("EMPLOYEE"))
           .param("firstname","Demo").param("lastname","Kunst").param("birthdate","1990-01-01"))
       .andExpect(status().isOk()).andReturn();
   var imageId = json.readTree(created.getResponse().getContentAsString()).path("imageEntity").path("imageId").asLong();
   var path = "/api/public/gallery-images/" + imageId;
   var image = mvc.perform(get(path)).andExpect(status().isOk())
       .andExpect(content().contentType("image/png")).andReturn();
   mvc.perform(get(path).header("If-None-Match", image.getResponse().getHeader("ETag")))
       .andExpect(status().isNotModified());
   var invalid = new org.springframework.mock.web.MockMultipartFile("createImageDto.image", "invalid.png", "image/png", new byte[]{1,2,3});
   mvc.perform(multipart("/api/admin/artists").file(invalid).with(user("editor").roles("EMPLOYEE"))
           .param("firstname","Demo").param("lastname","Kunst"))
       .andExpect(status().isBadRequest());
 }
}
