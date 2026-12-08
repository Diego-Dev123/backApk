package com.appdiev.ApiRest.services;

import com.appdiev.ApiRest.utils.ImageStorage;

import com.appdiev.ApiRest.dto.category.CategoryRespone;
import com.appdiev.ApiRest.dto.category.CreateCategoryRequest;
import com.appdiev.ApiRest.dto.category.mapper.CategoryMapper;
import com.appdiev.ApiRest.models.Category;
import com.appdiev.ApiRest.repositories.CategoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class CategoryService {

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private CategoryMapper categoryMapper;
    @Autowired
    private AuditService audit;

    //crear categorias
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public CategoryRespone create(CreateCategoryRequest request) throws IOException {

        Category category = new Category();

        category.setName(request.getName());
        category.setDescription(request.getDescription());
        Category categorySaved = categoryRepository.save(category);

        if(request.getFile() != null && !request.getFile().isEmpty()){
            categorySaved.setImage(ImageStorage.save(request.getFile(), "categories/" + categorySaved.getId()));
            categoryRepository.save(categorySaved);
        }
        CategoryRespone created = categoryMapper.toCategoryRespone(categorySaved);
        audit.record("CREATE", "CATEGORY", categorySaved.getId(), null, created);
        return created;
    }
    //listar categorias
    @Transactional
    @org.springframework.cache.annotation.Cacheable(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, key = "'categories' + ':' + T(com.appdiev.ApiRest.config.CacheConfig).audience()")
    public List<CategoryRespone> findAll(){
        List<Category> categories = categoryRepository.findByDeletedAtIsNull();
        return categories.stream().map(category -> {
            return categoryMapper.toCategoryRespone(category);
        }).toList();
    }

    //eliminar categorias
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public void delete(Long id){
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
            () -> new RuntimeException("La categoria no existe")
        );

        // borrado lógico: los productos quedan ocultos por la relación, sin marcarse
        category.setDeletedAt(LocalDateTime.now());
        categoryRepository.save(category);
        audit.record("DELETE", "CATEGORY", id, java.util.Map.of("name", category.getName()), null);
    }

    @Transactional(readOnly = true)
    public List<CategoryRespone> findTrash(){
        return categoryRepository.findByDeletedAtIsNotNullOrderByDeletedAtDesc()
                .stream().map(categoryMapper::toCategoryRespone).toList();
    }

    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public CategoryRespone restore(Long id){
        Category category = categoryRepository.findByIdAndDeletedAtIsNotNull(id).orElseThrow(
            () -> new RuntimeException("La categoria no existe en la papelera")
        );
        category.setDeletedAt(null);
        audit.record("RESTORE", "CATEGORY", id, null, java.util.Map.of("name", category.getName()));
        return categoryMapper.toCategoryRespone(categoryRepository.save(category));
    }
//
//    //actualizar
//
//
//
//
//
//            //saber si existe una imagen
//
//
//

    //claude
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public CategoryRespone update(Long id, CreateCategoryRequest request) {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
                () -> new RuntimeException("La categoria no existe")
        );
        Object before = categoryMapper.toCategoryRespone(category);

        category.setName(request.getName());
        category.setDescription(request.getDescription());

        Category updatedCategory = categoryRepository.save(category);
        CategoryRespone after = categoryMapper.toCategoryRespone(updatedCategory);
        audit.record("UPDATE", "CATEGORY", id, before, after);
        return after;
    }

    // Actualizar con imagen
    @Transactional
    @org.springframework.cache.annotation.CacheEvict(cacheNames = com.appdiev.ApiRest.config.CacheConfig.CATALOG, allEntries = true)
    public CategoryRespone updateWithImage(Long id, CreateCategoryRequest request) throws IOException {
        Category category = categoryRepository.findByIdAndDeletedAtIsNull(id).orElseThrow(
                () -> new RuntimeException("La categoria no existe")
        );
        Object before = categoryMapper.toCategoryRespone(category);

        category.setName(request.getName());
        category.setDescription(request.getDescription());

        if (category.getImage() != null) {
            Path previusImagePath = Paths.get("." + category.getImage());
            if (Files.exists(previusImagePath)) {
                Files.delete(previusImagePath);
            }
        }

        category.setImage(ImageStorage.save(request.getFile(), "categories/" + category.getId()));

        Category updatedCategory = categoryRepository.save(category);
        CategoryRespone after = categoryMapper.toCategoryRespone(updatedCategory);
        audit.record("UPDATE", "CATEGORY", id, before, after);
        return after;
    }

}
