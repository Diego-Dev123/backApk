package com.appdiev.ApiRest.services.engagement;

import com.appdiev.ApiRest.dto.product.mapper.ProductMapper;
import com.appdiev.ApiRest.dto.review.ReviewRequest;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.exceptions.ForbiddenException;
import com.appdiev.ApiRest.models.Review;
import com.appdiev.ApiRest.models.User;
import com.appdiev.ApiRest.repositories.*;
import com.appdiev.ApiRest.services.AuditService;
import com.appdiev.ApiRest.services.EngagementService;
import com.appdiev.ApiRest.services.OrderService;
import com.appdiev.ApiRest.services.PushNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EngagementServiceTest {

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderService orderService = mock(OrderService.class);
    private final EngagementService service = new EngagementService(mock(FavoriteRepository.class), reviews,
            mock(StockAlertRepository.class), mock(ProductRepository.class), orders, mock(UserRepository.class),
            mock(ProductMapper.class), orderService, mock(PushNotificationService.class), mock(AuditService.class));

    @BeforeEach
    void me() {
        User u = new User();
        u.setId(7L);
        when(orderService.currentUser()).thenReturn(u);
    }

    private ReviewRequest req(int rating) {
        ReviewRequest r = new ReviewRequest();
        r.setProductId(3L);
        r.setRating(rating);
        return r;
    }

    // sin pedido entregado no se puede calificar
    @Test
    void soloCompraVerificada() {
        when(orders.deliveredOrderIdsWithProduct(7L, 3L)).thenReturn(List.of());
        assertThrows(ForbiddenException.class, () -> service.createReview(req(5)));
        verify(reviews, never()).save(any());
    }

    // una sola reseña por producto
    @Test
    void noDuplica() {
        when(orders.deliveredOrderIdsWithProduct(7L, 3L)).thenReturn(List.of(10L));
        when(reviews.findByUserIdAndProductId(7L, 3L)).thenReturn(Optional.of(new Review()));
        assertThrows(ConflictException.class, () -> service.createReview(req(4)));
    }

    // fuera de 1..5 se rechaza antes de tocar la base
    @Test
    void calificacionValida() {
        assertThrows(IllegalArgumentException.class, () -> service.createReview(req(6)));
        assertThrows(IllegalArgumentException.class, () -> service.createReview(req(0)));
        verifyNoInteractions(reviews);
    }
}
