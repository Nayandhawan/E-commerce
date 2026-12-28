package com.stack.ecom.services.admin.category;

import com.stack.ecom.dto.CategoryDto;
import com.stack.ecom.entity.Category;
import com.stack.ecom.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import com.stack.ecom.exceptions.ValidationException;
import com.stack.ecom.repository.ProductRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CategoryServiceImpl implements CategoryService{

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryServiceImpl(CategoryRepository categoryRepository, ProductRepository productRepository){
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    public Category createCategory(CategoryDto categoryDto){
        Category category = new Category();
        if (categoryDto.getName() == null || categoryDto.getName().isBlank()) throw new ValidationException("Category name is required");
        category.setName(categoryDto.getName());
        category.setDescription(categoryDto.getDescription());

        return categoryRepository.save(category);
    }

    public List<Category> getAllCategories(){
        return categoryRepository.findAll();
    }

    public void deleteCategory(Long id){
        if (productRepository.existsByCategoryId(id)) throw new ValidationException("Move or delete this category's products first");
        categoryRepository.deleteById(id);
    }

    public Category updateCategory(Long id, CategoryDto categoryDto){
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ValidationException("Category not found"));
        if (categoryDto.getName() == null || categoryDto.getName().isBlank()) throw new ValidationException("Category name is required");
        category.setName(categoryDto.getName());
        category.setDescription(categoryDto.getDescription());
        return categoryRepository.save(category);
    }
}
