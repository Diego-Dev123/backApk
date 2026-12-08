package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.utils.ImageStorage;

import com.appdiev.ApiRest.dto.product.CreateProductRequest;
import com.appdiev.ApiRest.dto.product.ProductResponse;
import com.appdiev.ApiRest.dto.product.UpdateProductRequest;
import com.appdiev.ApiRest.dto.product.mapper.ProductMapper;
import com.appdiev.ApiRest.exceptions.ConflictException;
import com.appdiev.ApiRest.models.Category;
import com.appdiev.ApiRest.models.Product;
import com.appdiev.ApiRest.repositories.CategoryRepository;
import com.appdiev.ApiRest.repositories.ProductRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class ProductService {

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductMapper productMapper;
    @Autowired
    private AuditService audit;

    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public ProductResponse create(CreateProductRequest request)throws IOException {
        Category category = categoryRepository.findById(request.getId_category()).orElseThrow(
                () -> new RuntimeException("la categoria no existe")
        );
        if (category.getDeletedAt() != null) {
            throw new ConflictException("No se puede crear el producto porque su categoría está eliminada.");
        }

        Product product = new Product();
        product.setCategory(category);
        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setPrice(validPrice(request.getPrice()));
        product.setCostPrice(optionalMoney(request.getCost_price()));
        product.setTaxRate(validTaxRate(request.getTax_rate()));
        // stock inicial; vacío = sin control de inventario
        if (request.getStock() != null) {
            if (request.getStock() < 0) throw new IllegalArgumentException("El stock no puede ser negativo");
            product.setStock(request.getStock());
        }
        if (request.getLow_stock_threshold() != null && request.getLow_stock_threshold() >= 0) {
            product.setLowStockThreshold(request.getLow_stock_threshold());
        }

        Product savedProduct = productRepository.save(product);
        MultipartFile[] files = request.getFiles();

        if(files != null && files.length > 0){
            if (files.length >= 1 && !files[0].isEmpty()){
                savedProduct.setImage1(ImageStorage.save(files[0], "products/" + savedProduct.getId()));
            }

            if (files.length >= 2 && !files[1].isEmpty()){
                savedProduct.setImage2(ImageStorage.save(files[1], "products/" + savedProduct.getId()));
            }
            savedProduct = productRepository.save(savedProduct);

        }
        ProductResponse created = productMapper.toProductResponse(savedProduct);
        audit.record("CREATE", "PRODUCT", savedProduct.getId(), null, created);
        return created;
    }

//    //actualizar
//
//
//
//

    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public ProductResponse Update(Long id, UpdateProductRequest request) throws IOException {

        Product product = productRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
                () -> new RuntimeException("el producto no existe")
        );
        Object before = productMapper.toProductResponse(product);
        if (product.getCategory().getDeletedAt() != null) {
            throw new ConflictException("No se puede editar el producto porque su categoría está eliminada.");
        }

        product.setName(request.getName());
        product.setDescription(request.getDescription());
        product.setPrice(validPrice(request.getPrice()));
        product.setCostPrice(optionalMoney(request.getCost_price()));
        product.setTaxRate(validTaxRate(request.getTax_rate()));

        MultipartFile[] files = request.getFiles();
        Integer[] imageToUpdate = request.getImageToUpdate();

        if (files != null && imageToUpdate != null) {

            for (int i = 0; i < files.length && i < imageToUpdate.length; i++) {

                if (files[i] == null || files[i].isEmpty()) {
                    continue;
                }

                // nombre nuevo en cada cambio: la URL cambia y la caché de la app se actualiza sola
                String imagePath = ImageStorage.save(files[i], "products/" + product.getId());

                if (imageToUpdate[i] == 1) {
                    product.setImage1(imagePath);
                } else if (imageToUpdate[i] == 2) {
                    product.setImage2(imagePath);
                }
            }
        }

        Product updateProduct = productRepository.save(product);

        ProductResponse after = productMapper.toProductResponse(updateProduct);
        audit.record("UPDATE", "PRODUCT", id, before, after);
        return after;
    }

    @Transactional(readOnly = true)
    @org.springframework.cache.annotation.Cacheable(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, key = "'products' + ':' + T(com.appdiev.ApiRest.config.CacheConfig).audience()")
    public List<ProductResponse> findAll() {
        return productRepository.findByDeletedAtIsNullAndCategoryDeletedAtIsNull()
                .stream().map(productMapper::toProductResponse).collect(Collectors.toList());
    }

    @Transactional
    @org.springframework.cache.annotation.Cacheable(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, key = "'products:cat:' + #idCategory + ':' + T(com.appdiev.ApiRest.config.CacheConfig).audience()")
    public List<ProductResponse> findByCategoryId(Long idCategory){
        List<Product> products = productRepository.findByCategoryIdAndDeletedAtIsNullAndCategoryDeletedAtIsNull(idCategory);
        return products.stream().map(productMapper::toProductResponse).collect(Collectors.toList());
    }

    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public void delete(Long id){
        Product product = productRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
                () -> new RuntimeException("el producto no existe")
        );
        // borrado lógico: no se elimina el registro ni las imágenes
        product.setDeletedAt(LocalDateTime.now());
        productRepository.save(product);
        audit.record("DELETE", "PRODUCT", id, java.util.Map.of("name", product.getName()), null);
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> findTrash() {
        return productRepository.findByDeletedAtIsNotNullOrderByDeletedAtDesc()
                .stream().map(productMapper::toProductResponse).collect(Collectors.toList());
    }

    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public ProductResponse restore(Long id) {
        Product product = productRepository.findByIdAndDeletedAtIsNotNull(id).orElseThrow(
                () -> new RuntimeException("el producto no existe en la papelera")
        );
        if (product.getCategory().getDeletedAt() != null) {
            throw new ConflictException("No se puede restaurar el producto porque su categoría está eliminada.");
        }
        product.setDeletedAt(null);
        ProductResponse restored = productMapper.toProductResponse(productRepository.save(product));
        audit.record("RESTORE", "PRODUCT", id, null, java.util.Map.of("name", product.getName()));
        return restored;
    }


    private static java.math.BigDecimal validPrice(Double price) {
        if (price == null || price <= 0) throw new IllegalArgumentException("El precio debe ser mayor a 0");
        return java.math.BigDecimal.valueOf(price).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static java.math.BigDecimal optionalMoney(Double value) {
        if (value == null || value < 0) return null;
        return java.math.BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    // 0 (excluido), 5 o 19 son las tarifas de IVA en Colombia; null = tarifa general
    private static java.math.BigDecimal validTaxRate(Double rate) {
        if (rate == null || rate < 0) return null;
        if (rate >= 100) throw new IllegalArgumentException("Tarifa de IVA no válida");
        return java.math.BigDecimal.valueOf(rate).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
