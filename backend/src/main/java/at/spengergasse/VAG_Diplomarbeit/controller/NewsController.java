package at.spengergasse.VAG_Diplomarbeit.controller;

import at.spengergasse.VAG_Diplomarbeit.service.NewsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class NewsController {
    private final NewsService news;

    @GetMapping("/api/public/news")
    public List<NewsService.View> published() {
        return news.published();
    }

    @GetMapping("/api/staff/news")
    public List<NewsService.View> draftsAndPublished() {
        return news.all();
    }

    @PostMapping("/api/staff/news")
    @ResponseStatus(HttpStatus.CREATED)
    public NewsService.View create(@Valid @RequestBody NewsService.Input input) {
        return news.save(null, input);
    }

    @PutMapping("/api/staff/news/{id}")
    public NewsService.View update(@PathVariable long id, @Valid @RequestBody NewsService.Input input) {
        return news.save(id, input);
    }

    @DeleteMapping("/api/staff/news/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        news.delete(id);
    }
}
