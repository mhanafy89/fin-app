package app.finapp.category;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import app.finapp.common.ApiException;
import app.finapp.common.IdempotencyService;
import app.finapp.identity.CurrentUser;

/** Spending categories. Names are user-entered and never translated (ADR 0005). */
@Service
public class CategoryService {

    public record Category(UUID id, String name) {
    }

    private final JdbcClient jdbc;
    private final IdempotencyService idempotency;

    public CategoryService(JdbcClient jdbc, IdempotencyService idempotency) {
        this.jdbc = jdbc;
        this.idempotency = idempotency;
    }

    @Transactional
    public IdempotencyService.Outcome create(CurrentUser user, String idempotencyKey, String name) {
        String trimmed = name.strip();
        return idempotency.execute(user.id(), "category.create", idempotencyKey, "name=" + trimmed, id -> {
            try {
                jdbc.sql("insert into category (id, user_id, name) values (:id, :userId, :name)")
                        .param("id", id).param("userId", user.id()).param("name", trimmed)
                        .update();
            } catch (DuplicateKeyException e) {
                throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "DUPLICATE_CATEGORY",
                        "A category with this name already exists");
            }
        });
    }

    @Transactional(readOnly = true)
    public List<Category> list(CurrentUser user) {
        return jdbc.sql("""
                        select id, name from category
                        where user_id = :userId and archived_at is null
                        order by created_at, id
                        """)
                .param("userId", user.id())
                .query((rs, n) -> new Category(rs.getObject("id", UUID.class), rs.getString("name")))
                .list();
    }

    @Transactional(readOnly = true)
    public Category get(CurrentUser user, UUID id) {
        return jdbc.sql("select id, name from category where id = :id and user_id = :userId and archived_at is null")
                .param("id", id).param("userId", user.id())
                .query((rs, n) -> new Category(rs.getObject("id", UUID.class), rs.getString("name")))
                .optional()
                .orElseThrow(() -> ApiException.notFound("Category"));
    }
}
