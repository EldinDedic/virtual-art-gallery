package at.spengergasse.VAG_Diplomarbeit;

import at.spengergasse.VAG_Diplomarbeit.domain.Artist;
import at.spengergasse.VAG_Diplomarbeit.domain.Artwork;
import at.spengergasse.VAG_Diplomarbeit.domain.ArtworkRating;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtistRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRatingRepository;
import at.spengergasse.VAG_Diplomarbeit.repository.ArtworkRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ArtworkRatingIntegrationTests {
    private static final String COOKIE_NAME = "vag-rating-visitor";
    @Autowired MockMvc mvc;
    @Autowired ArtworkRepository artworks;
    @Autowired ArtworkRatingRepository ratings;
    @Autowired ArtistRepository artists;

    @Test
    void guestsCanRateAndReplaceTheirOwnVote() throws Exception {
        var path = ratingPath(testArtwork());
        var firstVisitor = browserCookie(path);
        var secondVisitor = browserCookie(path);
        assertThat(firstVisitor.getValue()).isNotEqualTo(secondVisitor.getValue());

        mvc.perform(put(path).cookie(firstVisitor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":5}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.ownStars").value(5))
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.average").value(5.0));

        mvc.perform(put(path).with(user("visitor").roles("CUSTOMER")).cookie(secondVisitor)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"stars\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownStars").value(2))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.average").value(3.5));

        mvc.perform(put(path).cookie(firstVisitor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownStars").value(4))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.average").value(3.0));

        mvc.perform(get(path).cookie(secondVisitor))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$.ownStars").value(2));
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.ownStars").doesNotExist())
                .andExpect(jsonPath("$.visitorId").doesNotExist());
    }

    @Test
    void galleryAndArtistWorksIncludeTheAverageOfRatedWorks() throws Exception {
        var artist = artists.save(Artist.builder().lastname("Bewertungstest").build());
        var rated = artworks.save(Artwork.builder().title("Bewertetes Werk").artist(artist).build());
        var unrated = artworks.save(Artwork.builder().title("Werk ohne Bewertung").artist(artist).build());
        var other = artworks.save(Artwork.builder().title("Weiteres Werk").build());
        ratings.saveAll(List.of(new ArtworkRating(rated, UUID.randomUUID(), 2),
                new ArtworkRating(rated, UUID.randomUUID(), 5), new ArtworkRating(other, UUID.randomUUID(), 4)));

        mvc.perform(get("/api/public/artworks")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ratingAverage").value(4.0))
                .andExpect(jsonPath("$[1].artworkId").value(unrated.getId()))
                .andExpect(jsonPath("$[1].ratingAverage").doesNotExist())
                .andExpect(jsonPath("$[2].artworkId").value(rated.getId()))
                .andExpect(jsonPath("$[2].ratingAverage").value(3.5));
        mvc.perform(get("/api/public/artists/" + artist.getArtistId() + "/artworks")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].ratingAverage").doesNotExist())
                .andExpect(jsonPath("$[1].ratingAverage").value(3.5));
    }

    @Test
    void galleryAndDetailsShareTheSameBrowserVote() throws Exception {
        var artist = artists.save(Artist.builder().lastname("Galeriebewertung").build());
        var artwork = artworks.save(Artwork.builder().title("Galeriewerk").artist(artist).build());
        var catalog = "/api/public/artworks";
        var artistId = artist.getArtistId().toString();
        var first = mvc.perform(get(catalog).param("artistId", artistId))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(cookie().path(COOKIE_NAME, catalog))
                .andExpect(cookie().httpOnly(COOKIE_NAME, true))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].ratingCount").value(0))
                .andReturn().getResponse().getCookie(COOKIE_NAME);

        var path = ratingPath(artwork.getId());
        mvc.perform(put(path).cookie(first).contentType(MediaType.APPLICATION_JSON).content("{\"stars\":4}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(get(path).cookie(first)).andExpect(jsonPath("$.ownStars").value(4));
        mvc.perform(get(catalog).cookie(first))
                .andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE))
                .andExpect(jsonPath("$[0].ownRatingStars").value(4));
        mvc.perform(get(catalog).param("artistId", artistId).cookie(first))
                .andExpect(jsonPath("$[0].ratingAverage").value(4.0))
                .andExpect(jsonPath("$[0].ratingCount").value(1))
                .andExpect(jsonPath("$[0].ownRatingStars").value(4));
        mvc.perform(get(catalog).param("artistId", artistId))
                .andExpect(jsonPath("$[0].ratingCount").value(1))
                .andExpect(jsonPath("$[0].ownRatingStars").doesNotExist());
        mvc.perform(get(catalog).param("artistId", Long.toString(Long.MAX_VALUE)).cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsInvalidVotesAndMissingWorks() throws Exception {
        var path = ratingPath(testArtwork());
        var visitor = browserCookie(path);
        for (var payload : new String[]{"{\"stars\":0}", "{\"stars\":6}", "{\"stars\":3.5}", "{\"stars\":\"3\"}", "{}"}) {
            mvc.perform(put(path).cookie(visitor).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{\"stars\":3}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(path).cookie(visitor))
                .andExpect(jsonPath("$.count").value(0));

        var missing = ratingPath(Long.MAX_VALUE);
        mvc.perform(get(missing)).andExpect(status().isNotFound());
        mvc.perform(put(missing).cookie(visitor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":3}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingAnArtworkRemovesItsVotes() throws Exception {
        var artworkId = testArtwork();
        var path = ratingPath(artworkId);
        var visitor = browserCookie(path);
        mvc.perform(put(path).cookie(visitor).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":3}"))
                .andExpect(status().isOk());
        var countBefore = ratings.count();
        mvc.perform(delete("/api/admin/artworks/" + artworkId).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        artworks.flush();
        assertThat(ratings.count()).isEqualTo(countBefore - 1);
    }

    private Cookie browserCookie(String path) throws Exception {
        var response = mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                .andExpect(jsonPath("$.count").value(0))
                .andReturn().getResponse();
        return response.getCookie(COOKIE_NAME);
    }

    private long testArtwork() {
        return artworks.save(Artwork.builder().title("Rating test artwork").build()).getId();
    }

    private String ratingPath(long artworkId) {
        return "/api/public/artworks/" + artworkId + "/rating";
    }
}
