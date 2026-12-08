package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.coupon.CouponRequest;
import com.appdiev.ApiRest.dto.coupon.CouponResponse;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.models.Category;
import com.appdiev.ApiRest.models.Coupon;
import com.appdiev.ApiRest.models.CouponRedemption;
import com.appdiev.ApiRest.models.Order;
import com.appdiev.ApiRest.models.Product;
import com.appdiev.ApiRest.repositories.CategoryRepository;
import com.appdiev.ApiRest.repositories.CouponRedemptionRepository;
import com.appdiev.ApiRest.repositories.CouponRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import com.appdiev.ApiRest.services.pricing.PricingService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CouponService {

    private static final Set<String> COUNTED = Set.of("RESERVED", "USED");

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final AuditService audit;
    private final StoreSettingsService settingsService;

    // devuelve el cupón si se puede usar; si no, lanza IllegalArgumentException con el motivo
    @Transactional(readOnly = true)
    public Coupon validate(String code, Long userId, List<Product> products, Map<Long, Long> quantities, boolean lock) {
        String normalized = normalize(code);
        Coupon c = (lock ? couponRepository.lockByCode(normalized) : couponRepository.findByCodeIgnoreCaseAndDeletedAtIsNull(normalized))
                .orElseThrow(() -> new IllegalArgumentException("El cupón no existe"));
        LocalDateTime now = LocalDateTime.now();
        if (!c.isActive()) throw new IllegalArgumentException("El cupón no está activo");
        if (c.getStartsAt() != null && now.isBefore(c.getStartsAt())) throw new IllegalArgumentException("El cupón aún no está vigente");
        if (c.getExpiresAt() != null && now.isAfter(c.getExpiresAt())) throw new IllegalArgumentException("El cupón venció");
        if (c.getMaxUses() != null && redemptionRepository.countUses(c.getId(), COUNTED) >= c.getMaxUses()) {
            throw new IllegalArgumentException("El cupón ya alcanzó su límite de usos");
        }
        // por cliente solo cuentan los usos pagados: un pedido sin pagar (que el cliente abandonó o reintenta)
        // no debe bloquearle su propio cupón
        if (c.getMaxUsesPerUser() != null && redemptionRepository.countUsesByUser(c.getId(), userId, Set.of("USED")) >= c.getMaxUsesPerUser()) {
            throw new IllegalArgumentException("Ya usaste este cupón");
        }
        BigDecimal gross = BigDecimal.ZERO, eligible = BigDecimal.ZERO;
        for (Product p : products) {
            // mismo precio que cobra PricingService (precio + IVA, oferta/preventa incluida)
            BigDecimal g = PricingService.finalPrice(p, settingsService.get().getGeneralTaxRate()).multiply(BigDecimal.valueOf(quantities.get(p.getId())));
            gross = gross.add(g);
            if (PricingService.appliesTo(c, p)) eligible = eligible.add(g);
        }
        if (c.getMinPurchase() != null && gross.compareTo(c.getMinPurchase()) < 0) {
            throw new IllegalArgumentException("Compra mínima de $" + c.getMinPurchase().stripTrailingZeros().toPlainString());
        }
        if (eligible.signum() == 0) throw new IllegalArgumentException("El cupón no aplica a estos productos");
        return c;
    }

    // dentro del checkout (cupón bloqueado): aparta el uso
    public void reserve(Coupon coupon, Order order, BigDecimal amount) {
        CouponRedemption r = new CouponRedemption();
        r.setCoupon(coupon);
        r.setUserId(order.getUser().getId());
        r.setOrderId(order.getId());
        r.setAmount(amount);
        redemptionRepository.save(r);
    }

    @Transactional
    public void markUsed(Long orderId) {
        redemptionRepository.findByOrderId(orderId).ifPresent(r -> r.setStatus("USED"));
    }

    @Transactional
    public void release(Long orderId) {
        redemptionRepository.findByOrderId(orderId).filter(r -> "RESERVED".equals(r.getStatus()))
                .ifPresent(r -> r.setStatus("RELEASED"));
    }

    // ---- ADMIN ----

    @Transactional(readOnly = true)
    public List<CouponResponse> findAll() {
        return couponRepository.findByDeletedAtIsNullOrderByCreatedAtDesc().stream().map(this::toResponse).toList();
    }

    @Transactional
    public CouponResponse create(CouponRequest request) {
        Coupon c = new Coupon();
        apply(c, request);
        if (couponRepository.findByCodeIgnoreCaseAndDeletedAtIsNull(c.getCode()).isPresent()) {
            throw new ConflictException("Ya existe un cupón con ese código");
        }
        CouponResponse created = toResponse(couponRepository.save(c));
        audit.record("CREATE", "COUPON", created.id(), null, created);
        return created;
    }

    @Transactional
    public CouponResponse update(Long id, CouponRequest request) {
        Coupon c = couponRepository.findById(id).filter(x -> x.getDeletedAt() == null)
                .orElseThrow(() -> new RuntimeException("El cupón no existe"));
        String oldCode = c.getCode();
        CouponResponse before = toResponse(c);
        apply(c, request);
        if (!oldCode.equals(c.getCode()) && couponRepository.findByCodeIgnoreCaseAndDeletedAtIsNull(c.getCode()).isPresent()) {
            throw new ConflictException("Ya existe un cupón con ese código");
        }
        CouponResponse after = toResponse(couponRepository.save(c));
        audit.record("UPDATE", "COUPON", id, before, after);
        return after;
    }

    // borrado lógico: los pedidos que lo usaron lo siguen referenciando
    @Transactional
    public void delete(Long id) {
        Coupon c = couponRepository.findById(id).orElseThrow(() -> new RuntimeException("El cupón no existe"));
        c.setDeletedAt(LocalDateTime.now());
        c.setActive(false);
        // libera el código para reutilizarlo
        audit.record("DELETE", "COUPON", id, java.util.Map.of("code", c.getCode()), null);
        c.setCode(c.getCode() + "#" + c.getId());
    }

    private void apply(Coupon c, CouponRequest r) {
        String code = normalize(r.getCode());
        if (code.length() < 3 || code.length() > 30 || !code.matches("[A-Z0-9_-]+")) {
            throw new IllegalArgumentException("Código de 3 a 30 letras, números, - o _");
        }
        String type = r.getType() == null ? "" : r.getType().toUpperCase();
        if (!type.equals("PERCENT") && !type.equals("FIXED")) throw new IllegalArgumentException("Tipo PERCENT o FIXED");
        if (r.getValue() == null || r.getValue().signum() <= 0) throw new IllegalArgumentException("El valor debe ser mayor a 0");
        if (type.equals("PERCENT") && r.getValue().compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("El porcentaje no puede pasar de 100");
        }
        if (r.getStartsAt() != null && r.getExpiresAt() != null && r.getExpiresAt().isBefore(r.getStartsAt())) {
            throw new IllegalArgumentException("El vencimiento es anterior al inicio");
        }
        if (r.getMaxUses() != null && r.getMaxUses() <= 0) throw new IllegalArgumentException("Límite de usos no válido");
        if (r.getMaxUsesPerUser() != null && r.getMaxUsesPerUser() <= 0) throw new IllegalArgumentException("Límite por cliente no válido");
        c.setCode(code);
        c.setDescription(r.getDescription() == null ? null : r.getDescription().trim());
        c.setType(type);
        c.setValue(r.getValue());
        c.setMaxDiscount(positiveOrNull(r.getMaxDiscount()));
        c.setMinPurchase(positiveOrNull(r.getMinPurchase()));
        c.setMaxUses(r.getMaxUses());
        c.setMaxUsesPerUser(r.getMaxUsesPerUser());
        c.setStartsAt(r.getStartsAt());
        c.setExpiresAt(r.getExpiresAt());
        c.setActive(r.getActive() == null || r.getActive());
        Set<Product> products = new HashSet<>(r.getProductIds() == null ? List.of() : productRepository.findAllById(r.getProductIds()));
        Set<Category> categories = new HashSet<>(r.getCategoryIds() == null ? List.of() : categoryRepository.findAllById(r.getCategoryIds()));
        c.setProducts(products);
        c.setCategories(categories);
    }

    private CouponResponse toResponse(Coupon c) {
        return new CouponResponse(c.getId(), c.getCode(), c.getDescription(), c.getType(), c.getValue(),
                c.getMaxDiscount(), c.getMinPurchase(), c.getMaxUses(), c.getMaxUsesPerUser(), c.getStartsAt(),
                c.getExpiresAt(), c.isActive(), redemptionRepository.countUses(c.getId(), Set.of("USED")),
                c.getProducts().stream().map(Product::getId).toList(),
                c.getCategories().stream().map(Category::getId).toList());
    }

    private static BigDecimal positiveOrNull(BigDecimal v) {
        return v == null || v.signum() <= 0 ? null : v;
    }

    public static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }
}
