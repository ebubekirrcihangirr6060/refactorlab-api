package com.refactorlab.api.dao;

import com.refactorlab.api.entity.CodeSnippet;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Veri erişimi EntityManager ile elle yazılır (Spring Data JPA KULLANILMAZ)
@Repository
public class CodeSnippetDAOJpaImpl implements CodeSnippetDAO {

    private static final Map<String, String> ALLOWED_SORT_FIELDS = Map.of(
            "id", "id",
            "title", "title",
            "language", "language",
            "createdAt", "createdAt"
    );

    private final EntityManager entityManager;

    // constructor injection
    public CodeSnippetDAOJpaImpl(EntityManager theEntityManager) {
        entityManager = theEntityManager;
    }

    // EKLEME: persist -> INSERT
    @Override
    public void save(CodeSnippet theSnippet) {
        entityManager.persist(theSnippet);
    }

    // KİMLİKLE BULMA: find -> SELECT ... WHERE id=?
    @Override
    public CodeSnippet findById(int theId) {
        return entityManager.find(CodeSnippet.class, theId);
    }

    // LİSTELEME: JPQL
    @Override
    public List<CodeSnippet> findAll() {
        TypedQuery<CodeSnippet> theQuery = entityManager.createQuery("FROM CodeSnippet ORDER BY id", CodeSnippet.class);
        return theQuery.getResultList();
    }

    // FİLTRELEME: parametreli JPQL + setParameter
    @Override
    public List<CodeSnippet> findByLanguage(String theLanguage) {
        TypedQuery<CodeSnippet> theQuery = entityManager.createQuery(
                "FROM CodeSnippet WHERE language = :theData ORDER BY id", CodeSnippet.class);
        theQuery.setParameter("theData", theLanguage);
        return theQuery.getResultList();
    }

    // GÜNCELLEME: merge -> UPDATE, güncel nesneyi döner
    @Override
    public CodeSnippet update(CodeSnippet theSnippet) {
        return entityManager.merge(theSnippet);
    }

    // SİLME: find + remove -> DELETE
    @Override
    public void deleteById(int theId) {
        CodeSnippet theSnippet = entityManager.find(CodeSnippet.class, theId);
        if (theSnippet != null) {
            entityManager.remove(theSnippet);
        }
    }

    // SAYFALAMA: beyaz listeden sıralama alanı + parametreli filtreler
    @Override
    public List<CodeSnippet> findPage(String language, String complexity, String bottleneck,
                                      String sortField, boolean asc, int offset, int limit) {
        String safeSortField = sortField != null ? ALLOWED_SORT_FIELDS.get(sortField) : null;
        if (safeSortField == null) {
            throw new IllegalArgumentException("Invalid sort field: " + sortField);
        }
        String dir = asc ? "ASC" : "DESC";
        // ikincil sıralama (id): eşit değerlerde sayfalar arası tutarlı sonuç için
        String orderBy = "id".equals(safeSortField) ? "s.id " + dir : "s." + safeSortField + " " + dir + ", s.id ASC";
        String whereClause = buildWhereClause(language, complexity, bottleneck);
        String jpql = "SELECT s FROM CodeSnippet s" + whereClause + " ORDER BY " + orderBy;
        TypedQuery<CodeSnippet> theQuery = entityManager.createQuery(jpql, CodeSnippet.class);
        bindFilterParameters(theQuery, language, complexity, bottleneck);
        theQuery.setFirstResult(offset);
        theQuery.setMaxResults(limit);
        return theQuery.getResultList();
    }

    // SAYIM: toplam kayıt sayısı (opsiyonel filtreler ile)
    @Override
    public long count(String language, String complexity, String bottleneck) {
        String whereClause = buildWhereClause(language, complexity, bottleneck);
        String jpql = "SELECT COUNT(s) FROM CodeSnippet s" + whereClause;
        TypedQuery<Long> theQuery = entityManager.createQuery(jpql, Long.class);
        bindFilterParameters(theQuery, language, complexity, bottleneck);
        Long result = theQuery.getSingleResult();
        return result != null ? result : 0L;
    }

    @Override
    public Map<String, Long> countByLanguage() {
        return countGroupedByField("s.language");
    }

    @Override
    public Map<String, Long> countByComplexityLevel() {
        return countGroupedByField("s.complexityLevel");
    }

    private Map<String, Long> countGroupedByField(String fieldExpr) {
        String jpql = "SELECT " + fieldExpr + ", COUNT(s) FROM CodeSnippet s GROUP BY " + fieldExpr
                + " ORDER BY COUNT(s) DESC, " + fieldExpr + " ASC";
        List<Object[]> rows = entityManager.createQuery(jpql, Object[].class).getResultList();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Object[] row : rows) {
            String key = (String) row[0];
            String normalizedKey = (key == null || key.isBlank()) ? "UNSPECIFIED" : key;
            long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
            counts.merge(normalizedKey, count, Long::sum);
        }
        return counts;
    }

    private String buildWhereClause(String language, String complexity, String bottleneck) {
        List<String> predicates = new ArrayList<>();
        if (hasText(language)) {
            predicates.add("s.language = :language");
        }
        if (hasText(complexity)) {
            predicates.add("s.complexityLevel = :complexity");
        }
        if (hasText(bottleneck)) {
            predicates.add("EXISTS (SELECT a.id FROM AnalysisResult a WHERE a.snippet = s AND LOWER(a.detectedSmells) LIKE :bottleneck ESCAPE '!')");
        }
        return predicates.isEmpty() ? "" : " WHERE " + String.join(" AND ", predicates);
    }

    private void bindFilterParameters(TypedQuery<?> query, String language, String complexity, String bottleneck) {
        if (hasText(language)) {
            query.setParameter("language", language);
        }
        if (hasText(complexity)) {
            query.setParameter("complexity", complexity);
        }
        if (hasText(bottleneck)) {
            query.setParameter("bottleneck", toLikePattern(bottleneck));
        }
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String toLikePattern(String text) {
        String escaped = text.toLowerCase(Locale.ROOT)
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }
}
