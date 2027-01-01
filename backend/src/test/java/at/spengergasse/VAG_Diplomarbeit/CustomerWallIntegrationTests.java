package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Customer;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.Role;
import at.spengergasse.VAG_Diplomarbeit.domain.authentication.User;
import at.spengergasse.VAG_Diplomarbeit.repository.CustomerWallRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.CustomerRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.authentication.UserRepository;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.CustomerService;
import at.spengergasse.VAG_Diplomarbeit.service.authentication.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CustomerWallIntegrationTests {
    private static final String ENDPOINT = "/api/customer/wall";
    @Autowired private MockMvc mvc;
    @Autowired private CustomerRepository customers;
    @Autowired private UserRepository users;
    @Autowired private CustomerWallRepository walls;
    @Autowired private CustomerService customerService;
    @Autowired private JwtService jwt;
    private static final Path IMAGES = Path.of(System.getProperty("java.io.tmpdir"),
            "vag-test-images", java.util.UUID.randomUUID().toString());

    @DynamicPropertySource
    static void configureTestImages(DynamicPropertyRegistry registry) {
        registry.add("mim.directory.images", IMAGES::toString);
    }

    @Test
    void onlyTheOwnerCanReadReplaceAndDeleteTheWallAcrossSessions() throws Exception {
        var first = customer("wall-first");
        var second = customer("wall-second");
        var token = token(first);
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isNoContent());
        mvc.perform(upload(token, "245.5", "320").file(photo(0x4079ab)))
                .andExpect(status().isNoContent());
        var alternateSession = token(first);
        var saved = mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, alternateSession))
                .andExpect(status().isOk()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("X-Wall-Height-Cm", "245.5"))
                .andExpect(header().string("X-Wall-Width-Cm", "320")).andReturn();
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, token(second)).param("customerId", first.getId().toString()))
                .andExpect(status().isNoContent());
        mvc.perform(delete(ENDPOINT).header(HttpHeaders.AUTHORIZATION, token(second)))
                .andExpect(status().isNoContent());
        mvc.perform(upload(alternateSession, "230", "360")).andExpect(status().isNoContent());
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk()).andExpect(header().string("X-Wall-Height-Cm", "230"))
                .andExpect(content().bytes(saved.getResponse().getContentAsByteArray()));
        mvc.perform(delete(ENDPOINT).header(HttpHeaders.AUTHORIZATION, token)).andExpect(status().isNoContent());
        mvc.perform(get(ENDPOINT).header(HttpHeaders.AUTHORIZATION, alternateSession)).andExpect(status().isNoContent());
    }

    @Test
    void invalidUploadsNeverReplaceAnExistingPhoto() throws Exception {
        var customer = customer("wall-invalid");
        var token = token(customer);
        mvc.perform(upload(token, "200", "310")).andExpect(status().isBadRequest());
        mvc.perform(upload(token, "200", "310").file(photo(0x224466))).andExpect(status().isNoContent());
        var original = walls.findById(customer.getId()).orElseThrow().getImageKey();
        for (String value : new String[]{"0", "-1", "abc", "0.0000001", "123456789"}) {
            mvc.perform(upload(token, value, "250").file(photo(0x332233))).andExpect(status().isBadRequest());
        }
        mvc.perform(upload(token, "220", "0")).andExpect(status().isBadRequest());
        mvc.perform(upload(token, "220", "240").file(new MockMultipartFile("photo", "bad.png", "image/png", new byte[]{1, 2})))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(token, "220", "240").file(new MockMultipartFile("photo", "big.jpg", "image/jpeg", new byte[5 * 1024 * 1024 + 1])))
                .andExpect(status().isBadRequest());
        assertThat(walls.findById(customer.getId()).orElseThrow().getImageKey()).isEqualTo(original);
        mvc.perform(get("/api/public/gallery-images/" + original)).andExpect(status().isBadRequest());
    }

    @Test
    void guestsAndStaffCannotReadOrModifyCustomerWalls() throws Exception {
        mvc.perform(get(ENDPOINT)).andExpect(status().isUnauthorized());
        for (String[] roles : new String[][]{{"ADMIN"}, {"EMPLOYEE"}, {"CUSTOMER", "ADMIN"}}) {
            var principal = user("staff").roles(roles);
            mvc.perform(get(ENDPOINT).with(principal)).andExpect(status().isForbidden());
            mvc.perform(multipart(HttpMethod.PUT, ENDPOINT).with(principal)).andExpect(status().isForbidden());
            mvc.perform(delete(ENDPOINT).with(principal)).andExpect(status().isForbidden());
        }
    }

    @Test
    void replacingAndDeletingAnAccountRemovePrivateFilesAfterCommit() throws Exception {
        var first = customer("wall-lifecycle");
        var token = token(first);
        mvc.perform(upload(token, "230", "370").file(photo(0x123456))).andExpect(status().isNoContent());
        var old = file(first);
        mvc.perform(upload(token, "200", "300").file(photo(0xcc9922))).andExpect(status().isNoContent());
        var current = file(first);
        assertThat(old).exists();
        assertThat(current).exists();
        TestTransaction.flagForCommit();
        TestTransaction.end();
        assertThat(old).doesNotExist();
        assertThat(current).exists();
        TestTransaction.start();
        customerService.deleteCustomerByUserId(first.getUser().getId());
        users.deleteById(first.getUser().getId());
        TestTransaction.flagForCommit();
        TestTransaction.end();
        assertThat(current).doesNotExist();
        assertThat(walls.existsById(first.getId())).isFalse();
    }

    private Customer customer(String username) {
        var account = new User();
        account.setUsername(username);
        account.setEmail(username + "@example.test");
        account.setRoles(Set.of(Role.CUSTOMER));
        account.setUnlocked(true);
        var customer = new Customer();
        customer.setUser(users.save(account));
        customer.setFirstname("Demo");
        customer.setLastname("Customer");
        return customers.saveAndFlush(customer);
    }

    private String token(Customer customer) {
        return "Bearer " + jwt.generateToken(customer.getUser().getUsername());
    }

    private MockMultipartHttpServletRequestBuilder upload(String token, String height, String width) {
        var request = multipart(HttpMethod.PUT, ENDPOINT);
        request.header(HttpHeaders.AUTHORIZATION, token).param("heightCm", height).param("widthCm", width);
        return request;
    }

    private MockMultipartFile photo(int color) throws Exception {
        var image = new BufferedImage(80, 60, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, color);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return new MockMultipartFile("photo", "fixture.png", "image/png", bytes.toByteArray());
    }

    private Path file(Customer customer) {
        var key = walls.findById(customer.getId()).orElseThrow().getImageKey();
        return IMAGES.resolve("private-walls").resolve(key + ".jpg");
    }
}
