package at.spengergasse.VAG_Diplomarbeit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.hamcrest.Matchers.containsString;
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
 mvc.perform(put("/api/admin/artists/" + id).with(user("admin").roles("ADMIN"))
     .param("firstname", "Ada").param("lastname", "Updated").param("birthdate", "1990-01-01")
     .param("profile.artMovement", "Beispielrichtung"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$.firstname").value("Ada"))
     .andExpect(jsonPath("$.lastname").value("Updated"));
 mvc.perform(post("/api/admin/artworks").with(user("admin").roles("ADMIN")).param("title","Testwerk").param("artistId",id).param("availabilityStatus","BOTH").param("price","50").param("rentPrice","5").param("createTechniqueDto.name","Öl").param("createTechniqueDto.createMaterialDtoList[0].name","Leinwand")).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Testwerk"));
 mvc.perform(get("/api/public/artists/" + id + "/artworks"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$[0].title").value("Testwerk"))
     .andExpect(jsonPath("$[0].artistName").value("Ada Updated"))
     .andExpect(jsonPath("$[0].artMovement").value("Beispielrichtung"))
     .andExpect(jsonPath("$[0].responseTechniqueDto.name").value("Öl"));
 mvc.perform(get("/api/public/artworks"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$[0].artMovement").value("Beispielrichtung"));
 mvc.perform(delete("/api/admin/artists/"+id).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
 }

 @Test void artistProfileKeepsContactsPrivateUntilAdminApproval() throws Exception {
   var created = mvc.perform(artistProfileForm(post("/api/admin/artists"), "Private Group", false)
       .with(user("admin").roles("ADMIN")))
       .andExpect(status().isOk()).andReturn();
   var id = json.readTree(created.getResponse().getContentAsString()).path("artistId").asText();
   var publicPath = "/api/public/artists/" + id;
   var adminPath = "/api/admin/artists/" + id;
   var adminProfilePath = "/api/admin/artist-profiles/" + id;

   mvc.perform(get(adminPath)).andExpect(status().isUnauthorized());
   mvc.perform(get(adminPath).with(user("admin").roles("ADMIN")))
       .andExpect(status().isOk())
       .andExpect(jsonPath("$.phoneNumber").value("000-0100"))
       .andExpect(jsonPath("$.profile.email").value("atelier@example.invalid"))
       .andExpect(jsonPath("$.profile.contactPublic").value(false));
   mvc.perform(get(adminProfilePath)).andExpect(status().isUnauthorized());
   mvc.perform(get(adminProfilePath).with(user("customer").roles("CUSTOMER")))
       .andExpect(status().isForbidden());
   mvc.perform(get(adminProfilePath).with(user("editor").roles("EMPLOYEE")))
       .andExpect(status().isForbidden());
   mvc.perform(get(adminProfilePath).with(user("admin").roles("ADMIN")))
       .andExpect(status().isOk())
       .andExpect(header().string("Cache-Control", containsString("no-store")))
       .andExpect(jsonPath("$.phoneNumber").value("000-0100"))
       .andExpect(jsonPath("$.email").value("atelier@example.invalid"))
       .andExpect(jsonPath("$.imageEntity").doesNotHaveJsonPath());
   mvc.perform(get(publicPath))
       .andExpect(status().isOk())
       .andExpect(header().string("Cache-Control", containsString("no-store")))
       .andExpect(jsonPath("$.phoneNumber").doesNotExist())
       .andExpect(jsonPath("$.email").doesNotExist())
       .andExpect(jsonPath("$.birthdate").value("1890-01-02"))
       .andExpect(jsonPath("$.deathDate").value("1970-01-02"))
       .andExpect(jsonPath("$.birthPlace").value("Beispielstadt"))
       .andExpect(jsonPath("$.paintingTechniques").value("Öl\nAquarell"))
       .andExpect(jsonPath("$.artMovement").value("Private Group"));
   mvc.perform(get("/api/public/artists"))
       .andExpect(status().isOk())
       .andExpect(jsonPath("$[0].profile").doesNotHaveJsonPath())
       .andExpect(jsonPath("$[0].phoneNumber").doesNotExist());

   mvc.perform(artistProfileForm(put(adminPath), "Public Group", true).with(user("admin").roles("ADMIN")))
       .andExpect(status().isOk());
   mvc.perform(get(publicPath).with(user("customer").roles("CUSTOMER")))
       .andExpect(status().isOk())
       .andExpect(jsonPath("$.phoneNumber").value("000-0100"))
       .andExpect(jsonPath("$.email").value("atelier@example.invalid"))
       .andExpect(jsonPath("$.artMovement").value("Public Group"));

   mvc.perform(put(adminPath).with(user("editor").roles("EMPLOYEE"))
       .param("lastname", "Fixture").param("phoneNumber", "000-0200"))
       .andExpect(status().isOk())
       .andExpect(jsonPath("$.profile.email").value("atelier@example.invalid"))
       .andExpect(jsonPath("$.profile.contactPublic").value(false));
   mvc.perform(get(publicPath))
       .andExpect(status().isOk())
       .andExpect(jsonPath("$.phoneNumber").doesNotExist())
       .andExpect(jsonPath("$.email").doesNotExist());
   mvc.perform(get("/api/public/artists/2147483647")).andExpect(status().isNotFound());
 }

 @Test void artistProfileRejectsInvalidEmailAndEmployeeApproval() throws Exception {
   mvc.perform(post("/api/admin/artists").with(user("admin").roles("ADMIN"))
       .param("lastname", "Fixture").param("profile.email", "invalid"))
       .andExpect(status().isBadRequest());
   mvc.perform(post("/api/admin/artists").with(user("editor").roles("EMPLOYEE"))
       .param("lastname", "Fixture").param("profile.contactPublic", "true"))
       .andExpect(status().isForbidden());
 }

 private MockHttpServletRequestBuilder artistProfileForm(MockHttpServletRequestBuilder request,
                                                         String movement, boolean contactPublic) {
   return request.param("firstname", "Ada").param("lastname", "Fixture")
       .param("phoneNumber", "000-0100").param("birthdate", "1890-01-02")
       .param("bio", "Fiktive Biografie für den Integrationstest.")
       .param("profile.email", "atelier@example.invalid")
       .param("profile.contactPublic", Boolean.toString(contactPublic))
       .param("profile.birthPlace", "Beispielstadt")
       .param("profile.deathDate", "1970-01-02")
       .param("profile.artMovement", movement)
       .param("profile.paintingTechniques", "Öl\nAquarell");
 }

 @Test void publicImagesUseCacheAndInvalidUploadsAreRejected() throws Exception {
   var output = new java.io.ByteArrayOutputStream();
   var source = new java.awt.image.BufferedImage(800, 400, java.awt.image.BufferedImage.TYPE_INT_RGB);
   var random = new java.util.Random(178);
   for (int y = 0; y < source.getHeight(); y++) {
       for (int x = 0; x < source.getWidth(); x++) source.setRGB(x, y, random.nextInt());
   }
   javax.imageio.ImageIO.write(source, "png", output);
   var valid = new org.springframework.mock.web.MockMultipartFile("createImageDto.image", "fixture.png", "image/png", output.toByteArray());
   var created = mvc.perform(multipart("/api/admin/artists").file(valid).with(user("editor").roles("EMPLOYEE"))
           .param("firstname","Demo").param("lastname","Kunst").param("birthdate","1990-01-01"))
       .andExpect(status().isOk()).andReturn();
   var imageId = json.readTree(created.getResponse().getContentAsString()).path("imageEntity").path("imageId").asLong();
   var path = "/api/public/gallery-images/" + imageId;
   var image = mvc.perform(get(path)).andExpect(status().isOk())
       .andExpect(content().contentType("image/png")).andExpect(content().bytes(output.toByteArray())).andReturn();
   var thumbnail = mvc.perform(get(path + "/thumbnail")).andExpect(status().isOk())
       .andExpect(content().contentType("image/jpeg")).andReturn().getResponse();
   var preview = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(thumbnail.getContentAsByteArray()));
   org.junit.jupiter.api.Assertions.assertEquals(640, preview.getWidth());
   org.junit.jupiter.api.Assertions.assertEquals(320, preview.getHeight());
   mvc.perform(get(path + "/thumbnail").header("If-None-Match", image.getResponse().getHeader("ETag")))
       .andExpect(status().isOk());
   mvc.perform(get(path + "/thumbnail").header("If-None-Match", thumbnail.getHeader("ETag")))
       .andExpect(status().isNotModified());
   mvc.perform(get("/api/public/gallery-images/2147483647/thumbnail")).andExpect(status().isNotFound());
   mvc.perform(get(path).header("If-None-Match", image.getResponse().getHeader("ETag")))
       .andExpect(status().isNotModified());
   var invalid = new org.springframework.mock.web.MockMultipartFile("createImageDto.image", "invalid.png", "image/png", new byte[]{1,2,3});
   mvc.perform(multipart("/api/admin/artists").file(invalid).with(user("editor").roles("EMPLOYEE"))
           .param("firstname","Demo").param("lastname","Kunst"))
       .andExpect(status().isBadRequest());
 }
}
