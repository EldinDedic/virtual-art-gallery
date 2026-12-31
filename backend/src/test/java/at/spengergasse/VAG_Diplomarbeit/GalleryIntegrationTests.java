package at.spengergasse.VAG_Diplomarbeit;
import at.spengergasse.VAG_Diplomarbeit.domain.ImageEntity;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ImageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
@ActiveProfiles("test")
@SpringBootTest @AutoConfigureMockMvc @Transactional
class GalleryIntegrationTests {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json;
 @Autowired ArtworkRepository artworks;
 @Autowired ImageRepository images;
 @Test void adminCanCreateEditAndReadArtistAndArtwork()throws Exception{
 var result=mvc.perform(post("/api/admin/artists").with(user("admin").roles("ADMIN")).param("firstname","Ada").param("lastname","Original").param("birthdate","1990-01-01").param("bio","Test" )).andExpect(status().isOk()).andReturn();
 String id=json.readTree(result.getResponse().getContentAsString()).get("artistId").asText();
 mvc.perform(put("/api/admin/artists/" + id).with(user("admin").roles("ADMIN"))
     .param("firstname", "Ada").param("lastname", "Updated").param("birthdate", "1990-01-01")
     .param("profile.artMovement", "Beispielrichtung"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$.firstname").value("Ada"))
     .andExpect(jsonPath("$.lastname").value("Updated"));
 mvc.perform(post("/api/admin/artworks").with(user("admin").roles("ADMIN"))
     .param("title", "Testwerk").param("artistId", id).param("availabilityStatus", "BOTH")
     .param("size", "35.56 x 25.4 cm").param("price", "50").param("rentPrice", "5")
     .param("createTechniqueDto.name", "Öl").param("createTechniqueDto.createMaterialDtoList[0].name", "Leinwand"))
     .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Testwerk"))
     .andExpect(jsonPath("$.size").value("35,56 × 25,4 cm"));
 mvc.perform(get("/api/public/artists/" + id + "/artworks"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$[0].title").value("Testwerk"))
     .andExpect(jsonPath("$[0].size").value("35,56 × 25,4 cm"))
     .andExpect(jsonPath("$[0].artistName").value("Ada Updated"))
     .andExpect(jsonPath("$[0].artMovement").value("Beispielrichtung"))
     .andExpect(jsonPath("$[0].responseTechniqueDto.name").value("Öl"));
 mvc.perform(get("/api/public/artworks"))
     .andExpect(status().isOk())
     .andExpect(jsonPath("$[0].artMovement").value("Beispielrichtung"));
 mvc.perform(delete("/api/admin/artists/"+id).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
 }

 @Test void galleryListsNewArtworksFirstIncludingWhenFilteredByArtist() throws Exception {
   var artistId = imageTestArtist();
   var otherArtistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   var titles = new String[]{"Altes Werk", "Anderer Künstler", "Neues Werk"};
   var artistIds = new String[]{artistId, otherArtistId, artistId};
   for (int index = 0; index < titles.length; index++) {
       mvc.perform(post("/api/admin/artworks").with(admin)
           .param("title", titles[index]).param("artistId", artistIds[index]).param("availabilityStatus", "BOTH")
           .param("size", "60 × 80 cm"))
           .andExpect(status().isOk());
   }
   mvc.perform(get("/api/public/artworks")).andExpect(status().isOk())
       .andExpect(jsonPath("$[0].title").value(titles[2]))
       .andExpect(jsonPath("$[1].title").value(titles[1]))
       .andExpect(jsonPath("$[2].title").value(titles[0]));
   mvc.perform(get("/api/public/artists/" + artistId + "/artworks")).andExpect(status().isOk())
       .andExpect(jsonPath("$.length()").value(2))
       .andExpect(jsonPath("$[0].title").value(titles[2]))
       .andExpect(jsonPath("$[1].title").value(titles[0]));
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

 @Test void additionalArtworkImagesAreOrderedAndOlderImageLinksStayPrivate() throws Exception {
   var artistId = imageTestArtist();
   var created = mvc.perform(artworkImageForm(multipart("/api/admin/artworks")
           .file(imageFile("createImageDto.image", 0xff9230))
           .file(imageFile("additionalImages", 0x188ceb))
           .file(imageFile("additionalImages", 0xc43ee1)), artistId).with(user("admin").roles("ADMIN")))
       .andExpect(status().isOk()).andReturn();
   var artwork = json.readTree(created.getResponse().getContentAsString());
   long id = artwork.path("artworkId").asLong();
   long mainImageId = artwork.path("imageDtoList").path("imageId").asLong();
   var detailPath = "/api/public/artworks/" + id + "/additional-images";
   var response = mvc.perform(get(detailPath)).andExpect(status().isOk())
       .andExpect(jsonPath("$.length()").value(2))
       .andExpect(jsonPath("$[0].imagePath").doesNotExist()).andReturn();
   var extras = json.readTree(response.getResponse().getContentAsString());
   long first = extras.get(0).path("imageId").asLong();
   long second = extras.get(1).path("imageId").asLong();
   org.junit.jupiter.api.Assertions.assertTrue(mainImageId < first && first < second);
   mvc.perform(get(extras.get(0).path("imageUrl").asText()))
       .andExpect(status().isOk()).andExpect(content().contentType("image/png"))
       .andExpect(content().bytes(imageFile("additionalImages", 0x188ceb).getBytes()));
   mvc.perform(get("/api/public/artworks"))
       .andExpect(jsonPath("$[0].imageDtoList.imageId").value(mainImageId))
       .andExpect(jsonPath("$[0].additionalImages").doesNotExist());

   var oldImage = new ImageEntity();
   oldImage.setArtwork(artworks.getReferenceById(id));
   oldImage.setImgPath("logo.png");
   long oldImageId = images.save(oldImage).getImageId();
   mvc.perform(get("/api/public/gallery-images/" + oldImageId)).andExpect(status().isNotFound());
   mvc.perform(get(detailPath)).andExpect(jsonPath("$.length()").value(2));
   images.delete(oldImage);

   var adminPath = "/api/admin/artworks/" + id;
   mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, adminPath).file(imageFile("additionalImages", 0x75d500)),
       artistId).with(user("admin").roles("ADMIN"))).andExpect(status().isOk())
       .andExpect(jsonPath("$.imageDtoList.imageId").value(mainImageId));
   mvc.perform(get(detailPath)).andExpect(jsonPath("$.length()").value(3))
       .andExpect(jsonPath("$[0].imageId").value(first))
       .andExpect(jsonPath("$[1].imageId").value(second));

   mvc.perform(delete(adminPath).with(user("admin").roles("ADMIN"))).andExpect(status().isOk());
   artworks.flush();
   mvc.perform(get(detailPath)).andExpect(status().isNotFound());
   mvc.perform(get("/api/public/gallery-images/" + first)).andExpect(status().isNotFound());
 }

 @Test void aSingleUploadFillsAnEmptyMainImageSlot() throws Exception {
   var artistId = imageTestArtist();
   var file = imageFile("additionalImages", 0xfeb619);
   var created = mvc.perform(artworkImageForm(multipart("/api/admin/artworks").file(file), artistId)
       .with(user("admin").roles("ADMIN"))).andExpect(status().isOk()).andReturn();
   var artwork = json.readTree(created.getResponse().getContentAsString());
   long id = artwork.path("artworkId").asLong();
   long image = artwork.path("imageDtoList").path("imageId").asLong();
   mvc.perform(get("/api/public/artworks/" + id + "/additional-images"))
       .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
   mvc.perform(get("/api/public/gallery-images/" + image))
       .andExpect(status().isOk()).andExpect(content().bytes(file.getBytes()));
 }

 @Test void artworkDimensionsAreRequiredAndValidatedBeforeCreateAndUpdate() throws Exception {
   var artistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   var path = "/api/admin/artworks";
   var created = mvc.perform(artworkImageForm(multipart(path).file(imageFile("additionalImages", 0x112233)), artistId)
       .with(admin)).andExpect(status().isOk()).andReturn();
   var id = json.readTree(created.getResponse().getContentAsString()).path("artworkId").asLong();
   for (var invalid : new String[]{"", "height x width", "0 × 5 cm", "5 × 0,00 cm", "-5 × 8 cm",
       "5 × 8", "5 × 8 mm", "5 cm", "2e3 × 5 cm", "1,2,3 × 5 cm", "5 × 8 cm extra"}) {
     mvc.perform(artworkForm(multipart(path), artistId).with(admin).param("size", invalid))
         .andExpect(status().isBadRequest());
     mvc.perform(artworkForm(multipart(HttpMethod.PUT, path + "/" + id), artistId).with(admin).param("size", invalid))
         .andExpect(status().isBadRequest());
   }
   mvc.perform(artworkForm(post(path), artistId).with(admin)).andExpect(status().isBadRequest());
   mvc.perform(artworkForm(put(path + "/" + id), artistId).with(admin)).andExpect(status().isBadRequest());
   mvc.perform(get("/api/public/artists/" + artistId + "/artworks"))
       .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].size").value("60 × 80 cm"));
   mvc.perform(artworkForm(put(path + "/" + id), artistId).with(admin).param("size", "0,5 × 10 cm"))
       .andExpect(status().isOk()).andExpect(jsonPath("$.size").value("0,5 × 10 cm"));
 }

 @Test void invalidAdditionalImagesAndUnauthorizedUploadsAreRejected() throws Exception {
   var artistId = imageTestArtist();
   var path = "/api/admin/artworks";
   mvc.perform(artworkImageForm(multipart(path).file(imageFile("additionalImages", 0xff0000)),
       artistId).with(user("visitor").roles("CUSTOMER"))).andExpect(status().isForbidden());
   var invalid = new MockMultipartFile("additionalImages", "bad.png", "image/png", new byte[] {1, 2, 3});
   mvc.perform(artworkImageForm(multipart(path).file(invalid), artistId)
       .with(user("admin").roles("ADMIN"))).andExpect(status().isBadRequest());
 }

 @Test void artworkImageEditorAddsUploadsAndPromotesTheNextImageOnlyAfterDeletion() throws Exception {
   var artistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   var created = mvc.perform(artworkImageForm(multipart("/api/admin/artworks")
       .file(imageFile("additionalImages", 0x671233)), artistId).with(admin))
       .andExpect(status().isOk()).andReturn();
   long id = json.readTree(created.getResponse().getContentAsString()).path("artworkId").asLong();
   var path = "/api/admin/artworks/" + id;
   var original = mvc.perform(get(path + "/images").with(admin))
       .andExpect(jsonPath("$[0].main").value(true))
       .andExpect(jsonPath("$[0].originalFilename").value("fixture.png")).andReturn();
   long originalId = json.readTree(original.getResponse().getContentAsString()).get(0).path("imageId").asLong();

   var legacyFile = new MockMultipartFile("createImageDto.image", "C:\\fakepath\\Detail.png", "image/png",
       imageFile("additionalImages", 0x971a8c).getBytes());
   mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, path).file(legacyFile), artistId).with(admin))
       .andExpect(status().isOk()).andExpect(jsonPath("$.imageDtoList.imageId").value(originalId));
   var appended = mvc.perform(get(path + "/images").with(admin))
       .andExpect(jsonPath("$.length()").value(2))
       .andExpect(jsonPath("$[1].originalFilename").value("Detail.png"))
       .andExpect(jsonPath("$[1].main").value(false)).andReturn();
   long detailId = json.readTree(appended.getResponse().getContentAsString()).get(1).path("imageId").asLong();
   mvc.perform(get(path + "/images").with(user("visitor").roles("CUSTOMER"))).andExpect(status().isForbidden());

   mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, path)
       .file(imageFile("additionalImages", 0x3a4ad1)), artistId)
       .param("removedImageIds", Long.toString(originalId)).with(admin))
       .andExpect(status().isOk()).andExpect(jsonPath("$.imageDtoList.imageId").value(detailId));
   mvc.perform(get(path + "/images").with(admin))
       .andExpect(jsonPath("$.length()").value(2))
       .andExpect(jsonPath("$[0].imageId").value(detailId))
       .andExpect(jsonPath("$[0].main").value(true))
       .andExpect(jsonPath("$[1].main").value(false));
   mvc.perform(get("/api/public/gallery-images/" + originalId)).andExpect(status().isNotFound());
   mvc.perform(get("/api/public/artworks/" + id + "/additional-images"))
       .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].originalFilename").doesNotExist());
 }

 @Test void removingAnImageFromAnotherArtworkIsRejected() throws Exception {
   var artistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   long[] ids = new long[2];
   long foreignImageId = -1;
   for (int index = 0; index < ids.length; index++) {
       var created = mvc.perform(artworkImageForm(multipart("/api/admin/artworks")
           .file(imageFile("additionalImages", 0xef102a)), artistId).with(admin))
           .andExpect(status().isOk()).andReturn();
       var artwork = json.readTree(created.getResponse().getContentAsString());
       ids[index] = artwork.path("artworkId").asLong();
       foreignImageId = artwork.path("imageDtoList").path("imageId").asLong();
   }
   mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, "/api/admin/artworks/" + ids[0]), artistId)
       .param("removedImageIds", Long.toString(foreignImageId)).with(admin)).andExpect(status().isBadRequest());
   mvc.perform(get("/api/public/gallery-images/" + foreignImageId)).andExpect(status().isOk());
 }

 @Test void artworkDetailsRoundTripAndLoadSeparatelyFromTheGallery() throws Exception {
   var admin = user("admin").roles("ADMIN");
   var employee = user("editor").roles("EMPLOYEE");
   var artistId = imageTestArtist();
   var create = artworkImageForm(multipart("/api/admin/artworks"), artistId).with(admin);
   Map<String, Object> details = Map.ofEntries(
       Map.entry("weight", "1,2 kg"),
       Map.entry("creationPlace", "Córdoba, Spanien"),
       Map.entry("creationStory", "Entstanden auf einer Reise."),
       Map.entry("artStyle", "Impressionismus"),
       Map.entry("motif", "Architektur, Stadtlandschaft"),
       Map.entry("pictureSupport", "Papier"),
       Map.entry("dominantColors", "Beige, Blau, Ocker"),
       Map.entry("framing", "Schwarzer Holzrahmen"),
       Map.entry("artworkType", "ORIGINAL"),
       Map.entry("uniquePiece", true),
       Map.entry("signed", false),
       Map.entry("signaturePosition", "Rechts unten"),
       Map.entry("certificateAvailable", true),
       Map.entry("edition", "7 von 50"),
       Map.entry("previousOwner", "Privatsammlung"),
       Map.entry("exhibitionHistory", "Fiktive Ausstellung"),
       Map.entry("literatureReferences", "Fiktive Publikation"),
       Map.entry("condition", "Sehr gut"),
       Map.entry("damage", "Keine sichtbaren Schäden"),
       Map.entry("restorations", "Keine bekannt"),
       Map.entry("wear", "Leichte Alterung des Papiers"),
       Map.entry("frameCondition", "Sehr gut"),
       Map.entry("conditionReport", "Condition Report verfügbar"),
       Map.entry("careInstructions", "Vor direkter Sonneneinstrahlung schützen"),
       Map.entry("recommendedEnvironment", "Trockene Innenräume")
   );
   details.forEach((key, value) -> create.param("details." + key, value.toString()));
   var created = mvc.perform(create)
       .andExpect(status().isOk())
       .andExpect(jsonPath("$.details").doesNotExist())
       .andReturn();
   long id = json.readTree(created.getResponse().getContentAsString()).path("artworkId").asLong();
   String path = "/api/admin/artworks/" + id;

   mvc.perform(get(path + "/details")).andExpect(status().isUnauthorized());
   mvc.perform(get(path + "/details").with(employee)).andExpect(status().isForbidden());
   mvc.perform(artworkImageForm(put(path), artistId).with(employee).param("details.weight", "2 kg"))
       .andExpect(status().isForbidden());
   mvc.perform(artworkImageForm(post("/api/admin/artworks"), artistId).with(employee).param("details.weight", "2 kg"))
       .andExpect(status().isForbidden());
   mvc.perform(artworkImageForm(put(path), artistId).with(employee)).andExpect(status().isOk());
   mvc.perform(artworkImageForm(put(path), artistId).with(admin).param("details.artworkType", "UNKNOWN"))
       .andExpect(status().isBadRequest());
   mvc.perform(artworkImageForm(put(path), artistId).with(admin).param("details.weight", "x".repeat(256)))
       .andExpect(status().isBadRequest());
   var stored = mvc.perform(get(path + "/details").with(admin)).andExpect(status().isOk())
       .andExpect(header().string("Cache-Control", "no-store"));
   String publicPath = "/api/public/artworks/" + id + "/details";
   var published = mvc.perform(get(publicPath)).andExpect(status().isOk())
       .andExpect(header().string("Cache-Control", "no-store"))
       .andExpect(jsonPath("$.length()").value(details.size()));
   for (var entry : details.entrySet()) {
     stored.andExpect(jsonPath("$." + entry.getKey()).value(entry.getValue()));
     published.andExpect(jsonPath("$." + entry.getKey()).value(entry.getValue()));
   }
   mvc.perform(get("/api/public/artworks/" + Long.MAX_VALUE + "/details")).andExpect(status().isNotFound());
   mvc.perform(get("/api/public/artists/" + artistId + "/artworks"))
       .andExpect(jsonPath("$[0].details").doesNotExist())
       .andExpect(jsonPath("$[0].previousOwner").doesNotExist());

   mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, path), artistId).with(admin)
       .param("details.artworkType", "").param("details.weight", "2 kg").param("details.certificateAvailable", "false"))
       .andExpect(status().isOk());
   mvc.perform(get(path + "/details").with(admin))
       .andExpect(jsonPath("$.weight").value("2 kg"))
       .andExpect(jsonPath("$.artworkType").doesNotExist())
       .andExpect(jsonPath("$.certificateAvailable").value(false))
       .andExpect(jsonPath("$.previousOwner").doesNotExist());

   mvc.perform(artworkImageForm(put(path), artistId).with(admin).param("details.artworkType", ""))
       .andExpect(status().isOk());
   mvc.perform(get(path + "/details").with(admin)).andExpect(status().isOk())
       .andExpect(jsonPath("$.weight").doesNotExist())
       .andExpect(jsonPath("$.certificateAvailable").doesNotExist());
   mvc.perform(get(publicPath)).andExpect(status().isOk())
       .andExpect(jsonPath("$.weight").doesNotExist())
       .andExpect(jsonPath("$.certificateAvailable").doesNotExist());
 }

 @Test void uploadedGalleryThumbnailIsSeparateFromTheOriginalsAndCanBeReplaced() throws Exception {
   var artistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   var main = imageFile("additionalImages", 0xff9230);
   var detail = imageFile("additionalImages", 0x188ceb);
   var thumbnail = imageFile("galleryThumbnail", 0x2ab450);
   var created = mvc.perform(artworkImageForm(multipart("/api/admin/artworks").file(main).file(detail), artistId)
       .with(admin)).andExpect(status().isOk()).andReturn();
   long id = json.readTree(created.getResponse().getContentAsString()).path("artworkId").asLong();
   String adminPath = "/api/admin/artworks/" + id;
   String detailPath = "/api/public/artworks/" + id + "/additional-images";
   String artistWorks = "/api/public/artists/" + artistId + "/artworks";
   var initialGallery = mvc.perform(get(artistWorks)).andExpect(jsonPath("$[0].galleryThumbnailUrl").doesNotExist())
       .andReturn();
   var initial = json.readTree(initialGallery.getResponse().getContentAsString()).get(0);
   String originalUrl = initial.path("imageDtoList").path("imageUrl").asText();
   String automaticUrl = initial.path("imageDtoList").path("thumbnailUrl").asText();
   mvc.perform(get(automaticUrl)).andExpect(status().isOk()).andExpect(content().bytes(main.getBytes()));

   var updated = mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, adminPath).file(thumbnail), artistId).with(admin))
       .andExpect(status().isOk()).andReturn();
   String thumbnailUrl = json.readTree(updated.getResponse().getContentAsString()).path("galleryThumbnailUrl").asText();
   mvc.perform(get("/api/public/artworks")).andExpect(jsonPath("$[0].galleryThumbnailUrl").value(thumbnailUrl))
       .andExpect(jsonPath("$[0].imageDtoList.imageUrl").value(originalUrl))
       .andExpect(jsonPath("$[0].imageDtoList.thumbnailUrl").value(automaticUrl));
   mvc.perform(get(artistWorks)).andExpect(jsonPath("$[0].galleryThumbnailUrl").value(thumbnailUrl));
   mvc.perform(get(thumbnailUrl)).andExpect(status().isOk()).andExpect(content().bytes(thumbnail.getBytes()));
   mvc.perform(get(originalUrl)).andExpect(status().isOk()).andExpect(content().bytes(main.getBytes()));
   var detailResponse = mvc.perform(get(detailPath)).andExpect(jsonPath("$.length()").value(1)).andReturn();
   var detailUrl = json.readTree(detailResponse.getResponse().getContentAsString()).get(0).path("imageUrl").asText();
   mvc.perform(get(detailUrl)).andExpect(status().isOk()).andExpect(content().bytes(detail.getBytes()));
   mvc.perform(get(adminPath + "/images").with(admin)).andExpect(jsonPath("$.length()").value(2));

   mvc.perform(artworkImageForm(put(adminPath), artistId).with(user("editor").roles("EMPLOYEE")))
       .andExpect(status().isOk()).andExpect(jsonPath("$.galleryThumbnailUrl").value(thumbnailUrl));
   var next = imageFile("galleryThumbnail", 0xaf6c02);
   var replacement = mvc.perform(artworkImageForm(multipart(HttpMethod.PUT, adminPath).file(next), artistId).with(admin))
       .andExpect(status().isOk()).andReturn();
   var nextUrl = json.readTree(replacement.getResponse().getContentAsString()).path("galleryThumbnailUrl").asText();
   org.junit.jupiter.api.Assertions.assertNotEquals(thumbnailUrl, nextUrl);
   mvc.perform(get(thumbnailUrl)).andExpect(status().isNotFound());
   mvc.perform(get(nextUrl)).andExpect(status().isOk()).andExpect(content().bytes(next.getBytes()));
   mvc.perform(delete(adminPath).with(admin)).andExpect(status().isOk());
   mvc.perform(get(nextUrl)).andExpect(status().isNotFound());
 }

 @Test void galleryThumbnailAcceptsExactly100kBAndRejectsInvalidOrUnauthorizedUploads() throws Exception {
   var path = "/api/admin/artworks";
   var artistId = imageTestArtist();
   var admin = user("admin").roles("ADMIN");
   var valid = imageFile("galleryThumbnail", 0xaf6c02);
   mvc.perform(artworkImageForm(multipart(path).file(valid), artistId))
       .andExpect(status().isUnauthorized());
   mvc.perform(artworkImageForm(multipart(path).file(valid), artistId).with(user("editor").roles("EMPLOYEE")))
       .andExpect(status().isForbidden());
   for (byte[] bytes : new byte[][] {new byte[0], new byte[] {1, 2, 3},
           java.util.Arrays.copyOf(valid.getBytes(), 100_001)}) {
       var file = new MockMultipartFile("galleryThumbnail", "invalid.png", "image/png", bytes);
       mvc.perform(artworkImageForm(multipart(path).file(file), artistId).with(admin))
           .andExpect(status().isBadRequest());
   }
   var atLimit = new MockMultipartFile("galleryThumbnail", "limit.png", "image/png",
       java.util.Arrays.copyOf(valid.getBytes(), 100_000));
   var created = mvc.perform(artworkImageForm(multipart(path).file(atLimit), artistId).with(admin))
       .andExpect(status().isOk()).andReturn();
   var work = json.readTree(created.getResponse().getContentAsString());
   long id = work.path("artworkId").asLong();
   mvc.perform(get(work.path("galleryThumbnailUrl").asText()))
       .andExpect(status().isOk()).andExpect(content().bytes(atLimit.getBytes()));
   mvc.perform(get(path + "/" + id + "/images").with(admin))
       .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
 }

 @Test void artworkUploadsAcceptExactly10MiBAndArtistUploadsKeepTheir5MiBLimit() throws Exception {
   String artistId = imageTestArtist();
   String artworksPath = "/api/admin/artworks";
   var admin = user("admin").roles("ADMIN");
   byte[] png = imageFile("additionalImages", 0x5e9c44).getBytes();
   int artworkLimit = 10 * 1024 * 1024;
   var atLimit = new MockMultipartFile("additionalImages", "limit.png", "image/png",
       java.util.Arrays.copyOf(png, artworkLimit));
   mvc.perform(artworkImageForm(multipart(artworksPath).file(atLimit), artistId).with(admin))
       .andExpect(status().isOk());

   var overLimit = new MockMultipartFile("additionalImages", "larger.png", "image/png",
       java.util.Arrays.copyOf(png, artworkLimit + 1));
   mvc.perform(artworkImageForm(multipart(artworksPath).file(overLimit), artistId).with(admin))
       .andExpect(status().isBadRequest());

   var overPortraitLimit = new MockMultipartFile("createImageDto.image", "portrait.png", "image/png",
       java.util.Arrays.copyOf(png, 5 * 1024 * 1024 + 1));
   mvc.perform(multipart("/api/admin/artists").file(overPortraitLimit).with(admin)
       .param("lastname", "Uploadtest"))
       .andExpect(status().isBadRequest());
 }

 private String imageTestArtist() throws Exception {
   var created = mvc.perform(post("/api/admin/artists").with(user("admin").roles("ADMIN"))
       .param("lastname", "Bildertest")).andExpect(status().isOk()).andReturn();
   return json.readTree(created.getResponse().getContentAsString()).path("artistId").asText();
 }

 private MockHttpServletRequestBuilder artworkImageForm(MockHttpServletRequestBuilder request, String artistId) {
   return artworkForm(request, artistId).param("size", "60 × 80 cm");
 }

 private MockHttpServletRequestBuilder artworkForm(MockHttpServletRequestBuilder request, String artistId) {
   return request.param("title", "Werk mit Detailbildern").param("artistId", artistId).param("availabilityStatus", "BOTH");
 }

 private MockMultipartFile imageFile(String part, int color) throws Exception {
   var image = new java.awt.image.BufferedImage(24, 16, java.awt.image.BufferedImage.TYPE_INT_RGB);
   image.setRGB(0, 0, color);
   var bytes = new java.io.ByteArrayOutputStream();
   javax.imageio.ImageIO.write(image, "png", bytes);
   return new MockMultipartFile(part, "fixture.png", "image/png", bytes.toByteArray());
 }
}
