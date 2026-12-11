package com.vaibhav.springreactdemo.product;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;
import org.springframework.data.mongodb.core.MongoTemplate;

@Component
@Profile({"dev", "demo"})
public class ProductSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductSeeder.class);
    private static final long RANDOM_SEED = 20261104L;
    private static final int BATCH_SIZE = 100;
    private static final List<SeedItem> CATALOGUE = List.of(
            new SeedItem("BOAT-141", "boAt Airdopes 141", "Wireless earbuds with a charging case.", "Electronics", 1299),
            new SeedItem("FAB-KURTA", "Fabindia Cotton Kurta", "Straight-cut cotton kurta for everyday wear.", "Clothing", 1699),
            new SeedItem("PRESTIGE-3L", "Prestige Pressure Cooker 3 L", "Three-litre stovetop pressure cooker.", "Home & Kitchen", 1799),
            new SeedItem("MALGUDI-PB", "Malgudi Days Paperback", "R. K. Narayan's short stories set in the fictional town of Malgudi.", "Books", 299),
            new SeedItem("NIVIA-5", "Nivia Storm Football Size 5", "Size 5 football for recreational outdoor play.", "Sports & Outdoors", 649),
            new SeedItem("HIMALAYA-150", "Himalaya Neem Face Wash 150 mL", "Neem face wash in a 150 mL tube.", "Beauty & Personal Care", 229),
            new SeedItem("FUNSKOOL-CARROM", "Funskool Carrom Board", "Family tabletop carrom set with coins and a striker.", "Toys & Games", 1199),
            new SeedItem("TATA-1KG", "Tata Salt 1 kg", "One-kilogram pack of iodised table salt.", "Grocery", 28),
            new SeedItem("CLASSMATE-A4", "Classmate A4 Notebook", "Ruled A4 notebook for school or office notes.", "Office Supplies", 89),
            new SeedItem("ATT-5KG", "Aashirvaad Atta 5 kg", "Five-kilogram bag of whole wheat flour.", "Grocery", 275),
            new SeedItem("AMUL-500G", "Amul Butter 500 g", "Refrigerated 500 g pack of salted butter.", "Grocery", 295),
            new SeedItem("MILTON-1L", "Milton Water Bottle 1 L", "Reusable one-litre bottle for daily use.", "Home & Kitchen", 349),
            new SeedItem("DELL-INSPIRON", "Dell Inspiron 15 Laptop", "15-inch everyday laptop for study and office work.", "Electronics", 45990));

    private static final Map<String, List<String>> CATEGORY_TAGS = Map.of(
            "Electronics", List.of("wireless", "smart", "portable", "electronics", "accessories"),
            "Clothing", List.of("casual", "fashion", "cotton", "everyday", "apparel"),
            "Home & Kitchen", List.of("home", "kitchen", "durable", "modern", "essentials"),
            "Books", List.of("reading", "bestseller", "fiction", "learning", "paperback"),
            "Sports & Outdoors", List.of("fitness", "outdoor", "training", "performance", "sports"),
            "Beauty & Personal Care", List.of("beauty", "skincare", "self-care", "daily", "wellness"),
            "Toys & Games", List.of("family", "creative", "educational", "play", "kids"),
            "Grocery", List.of("pantry", "organic", "snack", "natural", "grocery"),
            "Office Supplies", List.of("office", "workspace", "stationery", "professional", "supplies"));

    private final ProductRepository productRepository;
    private final MongoTemplate mongoTemplate;
    private final int recordCount;

    private final boolean demo;

    @Autowired
    public ProductSeeder(ProductRepository productRepository, MongoTemplate mongoTemplate, Environment environment,
            @Value("${app.seed.products.count:500}") int devRecordCount,
            @Value("${app.seed.enabled:false}") boolean demoEnabled) {
        this(productRepository, mongoTemplate, devRecordCount, demoEnabled,
                environment.acceptsProfiles(Profiles.of("demo")));
    }

    ProductSeeder(ProductRepository productRepository, MongoTemplate mongoTemplate, int recordCount) {
        this(productRepository, mongoTemplate, recordCount, false, false);
    }

    private ProductSeeder(ProductRepository productRepository, MongoTemplate mongoTemplate,
            int devRecordCount, boolean demoEnabled, boolean demo) {
        this.productRepository = productRepository;
        this.mongoTemplate = mongoTemplate;
        this.demo = demo;
        this.recordCount = demo ? (demoEnabled ? 500 : 0) : devRecordCount;
    }

    @Override
    public void run(String... args) {
        if (recordCount <= 0) {
            log.info("Product seeding skipped: configured record count is {}", recordCount);
            return;
        }
        if (productRepository.count() > 0) {
            log.info("Product seeding skipped: products collection is not empty");
            return;
        }

        Random random = new Random(RANDOM_SEED);
        List<Product> batch = new ArrayList<>(BATCH_SIZE);
        int inserted = 0;

        for (int i = 0; i < recordCount; i++) {
            SeedItem item = CATALOGUE.get(i % CATALOGUE.size());
            int lot = i / CATALOGUE.size() + 1;
            Product product = createProduct(item, random, lot);
            if (demo) {
                // Insert-only IDs prevent duplicate fixtures if bootstrap is started twice.
                product.setId("demo-catalogue-" + (i + 1));
            }
            batch.add(product);
            if (batch.size() == BATCH_SIZE || i == recordCount - 1) {
                mongoTemplate.insertAll(batch);
                inserted += batch.size();
                batch.clear();
            }
        }

        log.info("Seeded {} products across {} categories", inserted, CATEGORY_TAGS.size());
    }

    private Product createProduct(SeedItem item, Random random, int lot) {
        Product product = new Product();
        product.setName(item.name());
        product.setDescription(item.description());
        product.setCategory(item.category());
        product.setPrice(BigDecimal.valueOf(item.priceInRupees()).setScale(2));
        product.setStock(random.nextInt(501));
        product.setTags(selectTags(random, CATEGORY_TAGS.get(item.category())));
        product.setSpecs(Map.of("sku", "DEMO-" + item.sku() + "-" + lot));
        product.setActive(random.nextBoolean());
        return product;
    }

    private List<String> selectTags(Random random, List<String> availableTags) {
        List<String> shuffled = new ArrayList<>(availableTags);
        java.util.Collections.shuffle(shuffled, random);
        return List.copyOf(shuffled.subList(0, 2 + random.nextInt(4)));
    }

    private record SeedItem(String sku, String name, String description, String category, long priceInRupees) {
    }
}
