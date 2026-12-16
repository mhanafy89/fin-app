package app.finapp.category;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import app.finapp.category.CategoryService.Category;
import app.finapp.identity.CurrentUserProvider;

@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    public record CreateCategoryRequest(@NotBlank @Size(max = 100) String name) {
    }

    private final CategoryService categories;
    private final CurrentUserProvider currentUser;

    public CategoryController(CategoryService categories, CurrentUserProvider currentUser) {
        this.categories = categories;
        this.currentUser = currentUser;
    }

    @PostMapping
    ResponseEntity<Category> create(@RequestHeader("Idempotency-Key") String key,
                                    @Valid @RequestBody CreateCategoryRequest request) {
        var user = currentUser.get();
        var outcome = categories.create(user, key, request.name());
        var body = categories.get(user, outcome.resourceId());
        return outcome.replayed()
                ? ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body)
                : ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping
    List<Category> list() {
        return categories.list(currentUser.get());
    }

    @GetMapping("/{id}")
    Category get(@PathVariable UUID id) {
        return categories.get(currentUser.get(), id);
    }
}
