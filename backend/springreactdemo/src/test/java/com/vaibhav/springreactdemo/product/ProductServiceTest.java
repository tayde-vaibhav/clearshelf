package com.vaibhav.springreactdemo.product;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import com.vaibhav.springreactdemo.product.dto.ProductRequest;
import com.vaibhav.springreactdemo.product.dto.ProductResponse;
import com.vaibhav.springreactdemo.product.dto.ProductUpdateRequest;
import org.springframework.dao.OptimisticLockingFailureException;

@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private MongoTemplate mongoTemplate;

    private ProductService productService;

    @BeforeEach
    void setUp() {
        productService = new ProductService(productRepository, mongoTemplate, new ProductMapper());
    }

    @Test
    void createMapsAndPersistsProduct() {
        when(productRepository.save(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ProductResponse response = productService.create(validRequest());

        assertEquals("Trail Backpack", response.name());
        assertEquals("Outdoor", response.category());
        assertEquals(new BigDecimal("79.95"), response.price());
        verify(productRepository).save(any(Product.class));
    }

    @Test
    void getByIdThrowsWhenProductDoesNotExist() {
        when(productRepository.findById("missing-id")).thenReturn(Optional.empty());

        assertThrows(ProductNotFoundException.class, () -> productService.getById("missing-id"));
    }

    @Test
    void updateChangesExistingProduct() {
        Product existing = new Product();
        existing.setId("product-1");
        existing.setName("Old name");
        existing.setVersion(4L);
        when(productRepository.findById("product-1")).thenReturn(Optional.of(existing));
        when(productRepository.save(existing)).thenAnswer(invocation -> {
            existing.setVersion(existing.getVersion() + 1);
            return existing;
        });

        ProductResponse response = productService.update("product-1", validUpdateRequest(4L));

        assertEquals("product-1", response.id());
        assertEquals("Trail Backpack", response.name());
        assertEquals(5L, response.version());
    }

    @Test
    void updateRejectsStaleVersionWithoutSaving() {
        Product existing = new Product();
        existing.setId("product-1");
        existing.setVersion(5L);
        when(productRepository.findById("product-1")).thenReturn(Optional.of(existing));

        assertThrows(OptimisticLockingFailureException.class,
                () -> productService.update("product-1", validUpdateRequest(4L)));

        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void deleteRemovesExistingProduct() {
        Product existing = new Product();
        existing.setId("product-1");
        when(productRepository.findById("product-1")).thenReturn(Optional.of(existing));

        productService.delete("product-1");

        verify(productRepository).delete(existing);
    }

    @Test
    void searchCapsRequestedPageSizeAtOneHundred() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(0L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        var response = productService.search(null, null, null, null,
                PageRequest.of(0, 500, Sort.by("name")));

        assertEquals(100, response.size());
        assertEquals(0, response.totalElements());
        assertEquals(0, response.totalPages());
        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(query.capture(), eq(Product.class));
        assertEquals(100, query.getValue().getLimit());
    }

    @Test
    void searchAppliesFiltersStableSortAndBoundedOffset() {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(40L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());

        productService.search("Outdoor", new BigDecimal("10.00"), new BigDecimal("100.00"), "backpack",
                PageRequest.of(1, 20, Sort.by(Sort.Direction.ASC, "price")));

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).find(query.capture(), eq(Product.class));
        Query executed = query.getValue();
        assertEquals(20, executed.getLimit());
        assertEquals(20, executed.getSkip());
        assertEquals("Outdoor", executed.getQueryObject().get("category"));
        assertEquals(true, executed.getQueryObject().containsKey("$or"));
        assertEquals(true, executed.getSortObject().containsKey("price"));
        assertEquals(true, executed.getSortObject().containsKey("id"));
    }

    @Test
    void searchRejectsExcessiveOffsetAndUnknownSortFields() {
        assertThrows(IllegalArgumentException.class,
                () -> productService.search(null, null, null, null, PageRequest.of(101, 100)));
        assertThrows(IllegalArgumentException.class,
                () -> productService.search(null, null, null, null, PageRequest.of(0, 20, Sort.by("passwordHash"))));
    }

    static Stream<Arguments> operatorLikeSearchValues() {
        return Stream.of(
                Arguments.of("{\"$ne\":null}", "  (a+)+$  "),
                Arguments.of("{\"$where\":\"this.stock > 0\"}", "  .*  "),
                Arguments.of("{\"$gt\":\"\"}", "  ^qa-(a|aa)+$  "),
                Arguments.of("{\"$regex\":\".*\"}", "  {\"$ne\":null}  "));
    }

    @ParameterizedTest(name = "{index}: operator-like strings remain bound values")
    @MethodSource("operatorLikeSearchValues")
    void operatorLikeCategoryAndRegexLikeTextStayBoundInBothQueries(String category, String textQuery) {
        when(mongoTemplate.count(any(Query.class), eq(Product.class))).thenReturn(1L);
        when(mongoTemplate.find(any(Query.class), eq(Product.class))).thenReturn(List.of());
        BigDecimal min = new BigDecimal("10.00");
        BigDecimal max = new BigDecimal("100.00");

        productService.search(category, min, max, textQuery,
                PageRequest.of(2, 20, Sort.by(Sort.Direction.ASC, "price")));

        ArgumentCaptor<Query> countQuery = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<Query> findQuery = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(countQuery.capture(), eq(Product.class));
        verify(mongoTemplate).find(findQuery.capture(), eq(Product.class));
        assertEquals(category, countQuery.getValue().getQueryObject().get("category"));
        assertEquals(new Document("$gte", min).append("$lte", max), countQuery.getValue().getQueryObject().get("price"));
        Pattern expectedPattern = Pattern.compile(Pattern.quote(textQuery.trim()), Pattern.CASE_INSENSITIVE);
        Pattern namePattern = (Pattern) ((Document) ((List<?>) countQuery.getValue().getQueryObject().get("$or")).get(0)).get("name");
        Pattern descriptionPattern = (Pattern) ((Document) ((List<?>) countQuery.getValue().getQueryObject().get("$or")).get(1)).get("description");
        assertEquals(expectedPattern.pattern(), namePattern.pattern());
        assertEquals(expectedPattern.flags(), namePattern.flags());
        assertEquals(expectedPattern.pattern(), descriptionPattern.pattern());
        assertEquals(expectedPattern.flags(), descriptionPattern.flags());
        Document findDocument = findQuery.getValue().getQueryObject();
        assertEquals(category, findDocument.get("category"));
        assertEquals(new Document("$gte", min).append("$lte", max), findDocument.get("price"));
        Pattern findNamePattern = (Pattern) ((Document) ((List<?>) findDocument.get("$or")).get(0)).get("name");
        Pattern findDescriptionPattern = (Pattern) ((Document) ((List<?>) findDocument.get("$or")).get(1)).get("description");
        assertEquals(expectedPattern.pattern(), findNamePattern.pattern());
        assertEquals(expectedPattern.flags(), findNamePattern.flags());
        assertEquals(expectedPattern.pattern(), findDescriptionPattern.pattern());
        assertEquals(expectedPattern.flags(), findDescriptionPattern.flags());
        assertEquals(0, countQuery.getValue().getSkip());
        assertEquals(0, countQuery.getValue().getLimit());
        assertTrue(countQuery.getValue().getSortObject().isEmpty(), "Count query must not contain sort fields");
        assertEquals(40, findQuery.getValue().getSkip());
        assertEquals(20, findQuery.getValue().getLimit());
        assertEquals(new Document("price", 1).append("id", 1), findQuery.getValue().getSortObject());
        verifyNoInteractions(productRepository);
        verifyNoMoreInteractions(mongoTemplate);
    }

    private ProductRequest validRequest() {
        return new ProductRequest(
                "Trail Backpack",
                "Lightweight day pack for hiking.",
                "Outdoor",
                new BigDecimal("79.95"),
                25,
                List.of("hiking", "travel"),
                Map.of("capacityLitres", 28),
                true);
    }

    private ProductUpdateRequest validUpdateRequest(long version) {
        return new ProductUpdateRequest(
                "Trail Backpack",
                "Lightweight day pack for hiking.",
                "Outdoor",
                new BigDecimal("79.95"),
                25,
                List.of("hiking", "travel"),
                Map.of("capacityLitres", 28),
                true,
                version);
    }
}
