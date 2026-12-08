package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.dto.product.ProductResponse;
import com.appdiev.ApiRest.dto.product.mapper.ProductMapper;
import com.appdiev.ApiRest.models.PickupPoint;
import com.appdiev.ApiRest.models.Product;
import com.appdiev.ApiRest.models.ProductReminder;
import com.appdiev.ApiRest.repositories.PickupPointRepository;
import com.appdiev.ApiRest.repositories.ProductReminderRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import com.appdiev.ApiRest.repositories.UserRepository;
import com.appdiev.ApiRest.utils.CurrentUser;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

// lanzamientos programados, preventas, recordatorios y puntos de recogida
@Service
public class LaunchService {

    private static final Logger log = LoggerFactory.getLogger(LaunchService.class);

    private final ProductRepository products;
    private final ProductReminderRepository reminders;
    private final PickupPointRepository points;
    private final UserRepository users;
    private final ProductMapper mapper;
    private final AuditService audit;
    private final PushNotificationService push;

    public LaunchService(ProductRepository products, ProductReminderRepository reminders, PickupPointRepository points,
                         UserRepository users, ProductMapper mapper, AuditService audit, PushNotificationService push) {
        this.products = products;
        this.reminders = reminders;
        this.points = points;
        this.users = users;
        this.mapper = mapper;
        this.audit = audit;
        this.push = push;
    }

    public record LaunchRequest(@JsonProperty("launch_at") LocalDateTime launchAt,
                                @JsonProperty("presale_start_at") LocalDateTime presaleStartAt,
                                @JsonProperty("presale_end_at") LocalDateTime presaleEndAt,
                                @JsonProperty("presale_price") BigDecimal presalePrice,
                                @JsonProperty("presale_limit") Integer presaleLimit,
                                @JsonProperty("presale_ships_at") LocalDate presaleShipsAt) {
    }

    // solo ADMIN; todos los campos vacíos = sin lanzamiento ni preventa
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public ProductResponse configure(Long productId, LaunchRequest r) {
        Product p = products.lockAllByIds(List.of(productId)).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("El producto no existe"));
        boolean anyPresale = r.presaleStartAt() != null || r.presaleEndAt() != null || r.presalePrice() != null;
        if (anyPresale) {
            if (r.presaleStartAt() == null || r.presaleEndAt() == null || r.presalePrice() == null) {
                throw new IllegalArgumentException("La preventa necesita inicio, fin y precio");
            }
            if (!r.presaleEndAt().isAfter(r.presaleStartAt())) throw new IllegalArgumentException("La preventa debe terminar después de empezar");
            if (r.presalePrice().signum() <= 0) throw new IllegalArgumentException("El precio de preventa debe ser mayor a 0");
            if (r.presaleLimit() != null && r.presaleLimit() < p.getPresaleTaken()) {
                throw new IllegalArgumentException("Ya hay " + p.getPresaleTaken() + " unidades apartadas en preventa");
            }
            if (r.presaleLimit() != null && r.presaleLimit() <= 0) throw new IllegalArgumentException("El cupo debe ser mayor a 0");
            if (r.launchAt() != null && r.launchAt().isBefore(r.presaleEndAt())) {
                throw new IllegalArgumentException("El lanzamiento debe ser después de la preventa");
            }
        }
        Map<String, Object> before = snapshot(p);
        p.setLaunchAt(r.launchAt());
        p.setPresaleStartAt(r.presaleStartAt());
        p.setPresaleEndAt(r.presaleEndAt());
        p.setPresalePrice(r.presalePrice());
        p.setPresaleLimit(r.presaleLimit());
        p.setPresaleShipsAt(r.presaleShipsAt());
        audit.record("LAUNCH", "PRODUCT", p.getId(), before, snapshot(p));
        return mapper.toProductResponse(products.save(p));
    }

    private static Map<String, Object> snapshot(Product p) {
        Map<String, Object> m = new java.util.TreeMap<>();
        m.put("launch_at", String.valueOf(p.getLaunchAt()));
        m.put("presale_start_at", String.valueOf(p.getPresaleStartAt()));
        m.put("presale_end_at", String.valueOf(p.getPresaleEndAt()));
        m.put("presale_price", String.valueOf(p.getPresalePrice()));
        m.put("presale_limit", String.valueOf(p.getPresaleLimit()));
        return m;
    }

    // próximos lanzamientos y preventas activas (vitrina del cliente)
    @Transactional(readOnly = true)
    public List<ProductResponse> upcoming() {
        return products.findByDeletedAtIsNullAndCategoryDeletedAtIsNull().stream()
                .filter(p -> !"DISPONIBLE".equals(p.phase()))
                .sorted(java.util.Comparator.comparing((Product p) -> "PREVENTA".equals(p.phase()) ? 0 : 1)
                        .thenComparing(p -> p.getLaunchAt() != null ? p.getLaunchAt() : p.getPresaleStartAt(),
                                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .map(mapper::toProductResponse).toList();
    }

    @Transactional
    public void remind(Long productId, boolean on) {
        Long userId = CurrentUser.id();
        if (!on) {
            reminders.findByUserIdAndProductId(userId, productId).ifPresent(reminders::delete);
            return;
        }
        Product p = products.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new IllegalArgumentException("El producto no existe"));
        if ("DISPONIBLE".equals(p.phase())) throw new IllegalArgumentException("El producto ya está disponible");
        if (reminders.findByUserIdAndProductId(userId, productId).isPresent()) return;
        ProductReminder r = new ProductReminder();
        r.setUser(users.getReferenceById(userId));
        r.setProduct(p);
        reminders.save(r);
    }

    @Transactional(readOnly = true)
    public List<Long> myReminders() {
        return reminders.pendingProductIds(CurrentUser.id());
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 45_000)
    @Transactional
    public void sendDueReminders() {
        try {
            List<ProductReminder> due = reminders.due(LocalDateTime.now());
            for (ProductReminder r : due) {
                Product p = r.getProduct();
                boolean presale = p.inPresale();
                String token = r.getUser().getNotificationToken();
                if (token != null && !token.isBlank() && r.getUser().getDeletedAt() == null) {
                    push.send(List.of(token), presale ? "¡Comenzó la preventa!" : "¡Ya está disponible!",
                            p.getName() + (presale ? " en preventa por tiempo limitado" : " ya se puede comprar"),
                            Map.of("type", "PRODUCT_LAUNCH", "product_id", String.valueOf(p.getId()), "audience", "client"));
                }
                r.setNotifiedAt(LocalDateTime.now());
            }
            if (!due.isEmpty()) log.info("{} recordatorios de lanzamiento enviados", due.size());
        } catch (Exception e) {
            log.warn("No se pudieron enviar recordatorios: {}", e.getMessage());
        }
    }

    // ---------- puntos de recogida ----------

    @Transactional(readOnly = true)
    public List<PickupPoint> activePoints() {
        return points.findByActiveTrueOrderByNameAsc();
    }

    @Transactional(readOnly = true)
    public List<PickupPoint> allPoints() {
        return points.findAllByOrderByActiveDescNameAsc();
    }

    @Transactional
    public PickupPoint savePoint(Long id, PickupPoint in) {
        PickupPoint p = id == null ? new PickupPoint()
                : points.findById(id).orElseThrow(() -> new IllegalArgumentException("El punto no existe"));
        String name = req(in.getName(), "El nombre", 120);
        String address = req(in.getAddress(), "La dirección", 255);
        if (in.getLat() != null && (in.getLat() < -5 || in.getLat() > 14)) throw new IllegalArgumentException("Latitud fuera de Colombia");
        if (in.getLng() != null && (in.getLng() < -82 || in.getLng() > -66)) throw new IllegalArgumentException("Longitud fuera de Colombia");
        Map<String, Object> before = id == null ? null : audit.snapshot(p);
        p.setName(name);
        p.setAddress(address);
        p.setCity(opt(in.getCity(), 120));
        p.setLat(in.getLat());
        p.setLng(in.getLng());
        p.setSchedule(opt(in.getSchedule(), 500));
        p.setPhone(opt(in.getPhone(), 20));
        p.setInstructions(opt(in.getInstructions(), 500));
        p.setActive(id == null || in.isActive());
        PickupPoint saved = points.save(p);
        audit.record(id == null ? "CREATE" : "UPDATE", "PICKUP_POINT", saved.getId(), before, audit.snapshot(saved));
        return saved;
    }

    private static String req(String v, String label, int max) {
        if (v == null || v.isBlank()) throw new IllegalArgumentException(label + " es obligatorio");
        String t = v.trim();
        if (t.length() > max) throw new IllegalArgumentException(label + " es demasiado largo");
        return t;
    }

    private static String opt(String v, int max) {
        if (v == null || v.isBlank()) return null;
        String t = v.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
