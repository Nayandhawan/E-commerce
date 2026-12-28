package com.stack.ecom.services.admin.adminproduct;

import com.stack.ecom.dto.ProductDto;
import com.stack.ecom.entity.Category;
import com.stack.ecom.entity.Product;
import com.stack.ecom.entity.ProductImage;
import com.stack.ecom.entity.StockSubscription;
import com.stack.ecom.repository.CategoryRepository;
import com.stack.ecom.repository.ProductImageRepository;
import com.stack.ecom.repository.ProductRepository;
import com.stack.ecom.repository.StockSubscriptionRepository;
import com.stack.ecom.services.notification.NotificationService;
import com.stack.ecom.services.storage.ImageStorageService;
import com.stack.ecom.exceptions.ValidationException;
import com.stack.ecom.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class AdminProductServiceImpl implements AdminProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ImageStorageService imageStorageService;
    private final ProductImageRepository productImageRepository;
    private final StockSubscriptionRepository stockSubscriptionRepository;
    private final NotificationService notificationService;
    private final OrderRepository orderRepository;

    public AdminProductServiceImpl(ProductRepository productRepository, CategoryRepository categoryRepository,
                                   ImageStorageService imageStorageService,
                                   ProductImageRepository productImageRepository,
                                   StockSubscriptionRepository stockSubscriptionRepository,
                                   NotificationService notificationService,
                                   OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.imageStorageService = imageStorageService;
        this.productImageRepository = productImageRepository;
        this.stockSubscriptionRepository = stockSubscriptionRepository;
        this.notificationService = notificationService;
    }

    public ProductDto addProduct(ProductDto productDto) throws IOException {
        validate(productDto);
        Product product = new Product();
        product.setName(productDto.getName());
        product.setDescription(productDto.getDescription());
        product.setPrice(productDto.getPrice());
        String imgUrl = imageStorageService.save(productDto.getImg(), "products");
        product.setImgPath(imgUrl);
        product.setStockQuantity(productDto.getStockQuantity() != null ? productDto.getStockQuantity() : 100L);
        Category category = categoryRepository.findById(productDto.getCategoryId()).orElseThrow();
        product.setCategory(category);
        return productRepository.save(product).getDto();
    }

    public List<ProductDto> getAllProducts() {
        return productRepository.findAllWithCategory().stream().map(Product::getDto).collect(Collectors.toList());
    }

    public List<ProductDto> getAllProductsByName(String name) {
        return productRepository.findAllByNameContainingWithCategory(name).stream().map(Product::getDto).collect(Collectors.toList());
    }

    @Transactional
    public boolean deleteProductById(Long id) {
        Optional<Product> optionalProduct = productRepository.findById(id);
        if (optionalProduct.isPresent()) {
            // Deleting it would also delete its lines from past orders
            if (orderRepository.existsPlacedOrderWithProduct(id)) {
                throw new ValidationException("This product has been ordered, so it cannot be deleted. Set its stock to 0 instead.");
            }
            stockSubscriptionRepository.deleteAll(stockSubscriptionRepository.findByProductId(id));
            productImageRepository.deleteAll(productImageRepository.findByProductId(id));
            productRepository.deleteById(id);
            return true;
        }
        return false;
    }

    public ProductDto getProductById(Long productId) {
        return productRepository.findById(productId).map(Product::getDto).orElse(null);
    }

    @Transactional
    public ProductDto updateProduct(Long productId, ProductDto productDto) throws IOException {
        validate(productDto);
        Optional<Product> optionalProduct = productRepository.findById(productId);
        Optional<Category> optionalCategory = categoryRepository.findById(productDto.getCategoryId());
        if (optionalProduct.isPresent() && optionalCategory.isPresent()) {
            Product product = optionalProduct.get();
            product.setName(productDto.getName());
            product.setPrice(productDto.getPrice());
            product.setDescription(productDto.getDescription());
            product.setCategory(optionalCategory.get());

            if (productDto.getStockQuantity() != null) setStock(product, productDto.getStockQuantity());

            if (productDto.getImg() != null) {
                String imgUrl = imageStorageService.save(productDto.getImg(), "products");
                product.setImgPath(imgUrl);
                product.setImg(null);
            }
            return productRepository.save(product).getDto();
        }
        return null;
    }

    @Transactional
    public boolean updateStock(Long productId, long quantity) {
        Optional<Product> product = productRepository.findById(productId);
        product.ifPresent(p -> productRepository.save(setStock(p, quantity)));
        return product.isPresent();
    }

    private Product setStock(Product product, long quantity) {
        boolean backInStock = product.getStockQuantity() == 0 && quantity > 0;
        product.setStockQuantity(quantity);
        if (backInStock) {
            List<StockSubscription> subscriptions = stockSubscriptionRepository.findByProductId(product.getId());
            subscriptions.forEach(s -> notificationService.create(s.getUser().getId(),
                    "\"" + product.getName() + "\" is back in stock! Grab it before it runs out."));
            // Each customer asked to be told once
            stockSubscriptionRepository.deleteAll(subscriptions);
        }
        return product;
    }

    private static void validate(ProductDto dto) {
        if (dto.getName() == null || dto.getName().isBlank()) throw new ValidationException("Product name is required");
        if (dto.getPrice() == null || dto.getPrice() < 1) throw new ValidationException("Price must be at least ₹1");
        if (dto.getStockQuantity() != null && dto.getStockQuantity() < 0) throw new ValidationException("Stock cannot be negative");
        if (dto.getCategoryId() == null) throw new ValidationException("Category is required");
    }

    public List<Map<String, Object>> addProductImage(Long productId, MultipartFile file) throws IOException {
        Product product = productRepository.findById(productId).orElseThrow();
        String imgUrl = imageStorageService.save(file, "products");
        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setImgPath(imgUrl);
        productImageRepository.save(image);
        return getProductImages(productId);
    }

    public List<Map<String, Object>> getProductImages(Long productId) {
        return productImageRepository.findByProductId(productId).stream()
            .map(img -> Map.<String, Object>of("id", img.getId(), "imgUrl", img.getImgPath()))
            .collect(Collectors.toList());
    }

    public boolean deleteProductImage(Long productId, Long imageId) {
        Optional<ProductImage> opt = productImageRepository.findById(imageId);
        if (opt.isEmpty() || !opt.get().getProduct().getId().equals(productId)) return false;
        productImageRepository.deleteById(imageId);
        return true;
    }
}
