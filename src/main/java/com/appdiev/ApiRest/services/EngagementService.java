package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.product.ProductResponse;
import com.appdiev.ApiRest.dto.product.mapper.ProductMapper;
import com.appdiev.ApiRest.dto.review.ProductReviews;
import com.appdiev.ApiRest.dto.review.ReviewRequest;
import com.appdiev.ApiRest.dto.review.ReviewResponse;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.*;
import com.appdiev.ApiRest.repositories.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// favoritos, reseñas verificadas y alertas de disponibilidad
@Service
@RequiredArgsConstructor
public class EngagementService {

    private final FavoriteRepository favoriteRepository;
    private final ReviewRepository reviewRepository;
    private final StockAlertRepository alertRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductMapper productMapper;
    private final OrderService orderService;
    private final PushNotificationService push;
    private final AuditService audit;

    // ---- favoritos ----

    @Transactional(readOnly = true)
    public List<ProductResponse> favorites() {
        Long me = orderService.currentUser().getId();
        return favoriteRepository.findByUserIdOrderByCreatedAtDesc(me).stream()
                .map(Favorite::getProduct)
                .filter(p -> p.getDeletedAt() == null)
                .map(productMapper::toProductResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Long> favoriteIds() {
        Long me = orderService.currentUser().getId();
        return favoriteRepository.findByUserIdOrderByCreatedAtDesc(me).stream().map(f -> f.getProduct().getId()).toList();
    }

    // idempotente: agregar dos veces no duplica
    @Transactional
    public void addFavorite(Long productId) {
        Long me = orderService.currentUser().getId();
        if (favoriteRepository.findByUserIdAndProductId(me, productId).isPresent()) return;
        Product p = activeProduct(productId);
        Favorite f = new Favorite();
        f.setUserId(me);
        f.setProduct(p);
        favoriteRepository.save(f);
    }

    @Transactional
    public void removeFavorite(Long productId) {
        favoriteRepository.deleteByUserAndProduct(orderService.currentUser().getId(), productId);
    }

    // ---- reseñas ----

    @Transactional(readOnly = true)
    public ProductReviews reviews(Long productId) {
        User me = orderService.currentUser();
        List<Review> all = reviewRepository.findByProduct(productId);
        long[] dist = new long[5];
        all.forEach(r -> dist[r.getRating() - 1]++);
        double avg = all.isEmpty() ? 0 : Math.round(all.stream().mapToInt(Review::getRating).average().orElse(0) * 10) / 10.0;
        boolean reviewed = all.stream().anyMatch(r -> r.getUser().getId().equals(me.getId()));
        List<Long> delivered = orderRepository.deliveredOrderIdsWithProduct(me.getId(), productId);
        List<Long> distribution = new ArrayList<>();
        for (long d : dist) distribution.add(d);
        return new ProductReviews(avg, all.size(), distribution, !reviewed && !delivered.isEmpty(),
                delivered.isEmpty() ? null : delivered.get(0),
                all.stream().map(r -> toResponse(r, me.getId(), false)).toList());
    }

    @Transactional
    public ReviewResponse createReview(ReviewRequest request) {
        User me = orderService.currentUser();
        if (request.getProductId() == null) throw new IllegalArgumentException("Falta el producto");
        if (request.getRating() == null || request.getRating() < 1 || request.getRating() > 5) {
            throw new IllegalArgumentException("La calificación va de 1 a 5 estrellas");
        }
        String comment = request.getComment() == null ? null : request.getComment().trim();
        if (comment != null && comment.length() > 1000) throw new IllegalArgumentException("El comentario es muy largo");
        List<Long> delivered = orderRepository.deliveredOrderIdsWithProduct(me.getId(), request.getProductId());
        if (delivered.isEmpty()) throw new ForbiddenException("Solo puedes calificar productos que compraste y recibiste");
        if (reviewRepository.findByUserIdAndProductId(me.getId(), request.getProductId()).isPresent()) {
            throw new ConflictException("Ya calificaste este producto");
        }
        Review r = new Review();
        r.setUser(userRepository.getReferenceById(me.getId()));
        r.setProduct(productRepository.getReferenceById(request.getProductId()));
        r.setOrderId(delivered.get(0));
        r.setRating(request.getRating());
        r.setComment(comment == null || comment.isEmpty() ? null : comment);
        Review saved = reviewRepository.save(r);
        // aviso al admin para moderar o responder
        push.send(userRepository.findNotificationTokensByRole("ADMIN"), "Nueva reseña (" + r.getRating() + "★)",
                comment == null ? "Un cliente calificó un producto" : comment.substring(0, Math.min(80, comment.length())),
                Map.of("type", "NEW_REVIEW", "audience", "admin"));
        return toResponse(saved, me.getId(), false);
    }

    // productos entregados que el cliente aún no califica
    @Transactional(readOnly = true)
    public List<ProductResponse> pendingReviews() {
        Long me = orderService.currentUser().getId();
        List<Long> reviewed = reviewRepository.reviewedProductIds(me);
        return orderRepository.findByUserIdOrderByCreatedATDesc(me).stream()
                .filter(o -> OrderStatus.ENTREGADO.name().equals(o.getStatus()))
                .flatMap(o -> o.getOrderHasProducts().stream().map(OrderHasProduct::getProduct))
                .filter(p -> !reviewed.contains(p.getId()) && p.getDeletedAt() == null)
                .distinct()
                .map(productMapper::toProductResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> adminReviews() {
        return reviewRepository.findAllForAdmin().stream().map(r -> toResponse(r, null, true)).toList();
    }

    @Transactional
    public ReviewResponse reply(Long id, String text) {
        Review r = reviewRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("La reseña no existe"));
        String reply = text == null ? "" : text.trim();
        if (reply.length() > 1000) throw new IllegalArgumentException("La respuesta es muy larga");
        String before = r.getAdminReply();
        r.setAdminReply(reply.isEmpty() ? null : reply);
        r.setRepliedAt(reply.isEmpty() ? null : LocalDateTime.now());
        audit.record("UPDATE", "REVIEW", id, Map.of("admin_reply", String.valueOf(before)), Map.of("admin_reply", String.valueOf(r.getAdminReply())));
        if (!reply.isEmpty()) {
            push.send(List.of(nz(r.getUser().getNotificationToken())), "Respondieron tu reseña", reply.substring(0, Math.min(80, reply.length())),
                    Map.of("type", "REVIEW_REPLY", "audience", "client"));
        }
        return toResponse(r, null, true);
    }

    // ocultar/mostrar el comentario; la calificación no se toca
    @Transactional
    public ReviewResponse setHidden(Long id, boolean hidden) {
        Review r = reviewRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("La reseña no existe"));
        audit.record("UPDATE", "REVIEW", id, Map.of("comment_hidden", r.isCommentHidden()), Map.of("comment_hidden", hidden));
        r.setCommentHidden(hidden);
        return toResponse(r, null, true);
    }

    // ---- alertas de disponibilidad ----

    @Transactional(readOnly = true)
    public List<Long> alertIds() {
        return alertRepository.productIdsOf(orderService.currentUser().getId());
    }

    @Transactional
    public void subscribe(Long productId) {
        User me = orderService.currentUser();
        if (alertRepository.findByUserIdAndProductId(me.getId(), productId).isPresent()) return;
        Product p = activeProduct(productId);
        if (!p.tracksStock() || p.available() > 0) throw new IllegalArgumentException("El producto ya está disponible");
        StockAlert a = new StockAlert();
        a.setUser(userRepository.getReferenceById(me.getId()));
        a.setProduct(p);
        alertRepository.save(a);
    }

    @Transactional
    public void unsubscribe(Long productId) {
        alertRepository.findByUserIdAndProductId(orderService.currentUser().getId(), productId).ifPresent(alertRepository::delete);
    }

    // lo llama el inventario cuando un producto vuelve a tener unidades
    @Transactional
    public void notifyBackInStock(Product product) {
        List<StockAlert> alerts = alertRepository.findByProduct(product.getId());
        if (alerts.isEmpty()) return;
        List<String> tokens = alerts.stream().map(a -> nz(a.getUser().getNotificationToken())).toList();
        push.send(tokens, "¡Volvió " + product.getName() + "!", "Ya hay unidades disponibles. Corre antes de que se agote",
                Map.of("type", "BACK_IN_STOCK", "product_id", String.valueOf(product.getId()), "audience", "client"));
        alertRepository.deleteAll(alerts);
    }

    private Product activeProduct(Long id) {
        return productRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(() -> new IllegalArgumentException("El producto no existe"));
    }

    private ReviewResponse toResponse(Review r, Long me, boolean admin) {
        String name = r.getUser().getName() + " " + (r.getUser().getLastname() == null || r.getUser().getLastname().isEmpty()
                ? "" : r.getUser().getLastname().charAt(0) + ".");
        boolean mine = me != null && r.getUser().getId().equals(me);
        // comentario oculto: el autor y el admin lo siguen viendo
        String comment = r.isCommentHidden() && !admin && !mine ? null : r.getComment();
        return new ReviewResponse(r.getId(), r.getProduct().getId(), admin ? r.getProduct().getName() : null, name.trim(),
                r.getRating(), comment, r.isCommentHidden(), r.getAdminReply(), r.getCreatedAt(), mine);
    }

    private static String nz(String v) {
        return v == null ? "" : v;
    }
}
