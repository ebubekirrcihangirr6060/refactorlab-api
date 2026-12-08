package com.refactorlab.api.dao;

import com.refactorlab.api.entity.CodeSnippet;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.List;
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

    // SAYFALAMA: beyaz listeden sıralama alanı + parametreli dil filtresi
    @Override
    public List<CodeSnippet> findPage(String language, String sortField, boolean asc, int offset, int limit) {
        String safeSortField = sortField != null ? ALLOWED_SORT_FIELDS.get(sortField) : null;
        if (safeSortField == null) {
            throw new IllegalArgumentException("Invalid sort field: " + sortField);
        }
        String dir = asc ? "ASC" : "DESC";
        // ikincil sıralama (id): eşit değerlerde sayfalar arası tutarlı sonuç için
        String orderBy = "id".equals(safeSortField) ? "id " + dir : safeSortField + " " + dir + ", id ASC";
        boolean hasLanguage = language != null && !language.isBlank();
        String jpql = hasLanguage
                ? "FROM CodeSnippet WHERE language = :language ORDER BY " + orderBy
                : "FROM CodeSnippet ORDER BY " + orderBy;
        TypedQuery<CodeSnippet> theQuery = entityManager.createQuery(jpql, CodeSnippet.class);
        if (hasLanguage) {
            theQuery.setParameter("language", language);
        }
        theQuery.setFirstResult(offset);
        theQuery.setMaxResults(limit);
        return theQuery.getResultList();
    }

    // SAYIM: toplam kayıt sayısı (opsiyonel dil filtresi ile)
    @Override
    public long count(String language) {
        boolean hasLanguage = language != null && !language.isBlank();
        String jpql = hasLanguage
                ? "SELECT COUNT(c) FROM CodeSnippet c WHERE c.language = :language"
                : "SELECT COUNT(c) FROM CodeSnippet c";
        TypedQuery<Long> theQuery = entityManager.createQuery(jpql, Long.class);
        if (hasLanguage) {
            theQuery.setParameter("language", language);
        }
        Long result = theQuery.getSingleResult();
        return result != null ? result : 0L;
    }
}
