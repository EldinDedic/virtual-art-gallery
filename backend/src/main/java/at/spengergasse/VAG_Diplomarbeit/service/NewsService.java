package at.spengergasse.VAG_Diplomarbeit.service;

import at.spengergasse.VAG_Diplomarbeit.domain.NewsArticle;
import at.spengergasse.VAG_Diplomarbeit.repository.NewsArticleRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewsService {
    private static final PageRequest RECENT = PageRequest.of(0, 50);
    private final NewsArticleRepository articles;

    public record Input(@NotBlank @Size(max = 150) String title,
                        @NotBlank @Size(max = 5000) String content,
                        boolean published) {}
    public record View(long id, String title, String content, Instant createdAt, boolean published) {}

    public List<View> published() {
        return articles.findByPublishedTrueOrderByCreatedAtDesc(RECENT).stream().map(this::view).toList();
    }

    public List<View> all() {
        return articles.findAllByOrderByCreatedAtDesc(RECENT).stream().map(this::view).toList();
    }

    @Transactional
    public View save(Long id, Input input) {
        var now = Instant.now();
        var article = id == null ? new NewsArticle() : find(id);
        if (id == null) article.setCreatedAt(now);
        article.setTitle(input.title().trim());
        article.setContent(input.content().trim());
        article.setPublished(input.published());
        article.setUpdatedAt(now);
        return view(articles.save(article));
    }

    @Transactional
    public void delete(long id) {
        articles.delete(find(id));
    }

    private NewsArticle find(long id) {
        return articles.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Kunstnews nicht gefunden."));
    }

    private View view(NewsArticle article) {
        return new View(article.getId(), article.getTitle(), article.getContent(), article.getCreatedAt(),
                article.isPublished());
    }
}
