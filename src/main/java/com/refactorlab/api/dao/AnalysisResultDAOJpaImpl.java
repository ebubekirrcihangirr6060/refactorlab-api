package com.refactorlab.api.dao;

import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Repository
public class AnalysisResultDAOJpaImpl implements AnalysisResultDAO {

    private final EntityManager entityManager;

    public AnalysisResultDAOJpaImpl(EntityManager theEntityManager) {
        entityManager = theEntityManager;
    }

    @Override
    public void save(AnalysisResult theResult) {
        entityManager.persist(theResult);
    }

    @Override
    public AnalysisResult findById(int theId) {
        return entityManager.find(AnalysisResult.class, theId);
    }

    @Override
    public List<AnalysisResult> findAll() {
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(
                "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet ORDER BY a.id DESC", AnalysisResult.class);
        return theQuery.getResultList();
    }

    @Override
    public List<AnalysisResult> findByStatus(ReviewStatus theStatus) {
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(
                "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet WHERE a.reviewStatus = :theStatus ORDER BY a.id DESC",
                AnalysisResult.class);
        theQuery.setParameter("theStatus", theStatus);
        return theQuery.getResultList();
    }

    @Override
    public List<AnalysisResult> findBySnippetId(int theSnippetId) {
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(
                "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet WHERE a.snippet.id = :theData ORDER BY a.id DESC",
                AnalysisResult.class);
        theQuery.setParameter("theData", theSnippetId);
        return theQuery.getResultList();
    }

    @Override
    public void update(AnalysisResult theResult) {
        entityManager.merge(theResult);
    }

    // Snippet silinmeden önce ona bağlı analizler silinir (yabancı anahtar)
    @Override
    public int deleteBySnippetId(int theSnippetId) {
        return entityManager.createQuery("DELETE FROM AnalysisResult WHERE snippet.id = :theData")
                .setParameter("theData", theSnippetId)
                .executeUpdate();
    }

    @Override
    public List<AnalysisResult> findPage(ReviewStatus theStatus, int offset, int limit) {
        String jpql = theStatus != null
                ? "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet WHERE a.reviewStatus = :theStatus ORDER BY a.id DESC"
                : "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet ORDER BY a.id DESC";
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(jpql, AnalysisResult.class);
        if (theStatus != null) {
            theQuery.setParameter("theStatus", theStatus);
        }
        theQuery.setFirstResult(offset);
        theQuery.setMaxResults(limit);
        return theQuery.getResultList();
    }

    @Override
    public long count(ReviewStatus theStatus) {
        String jpql = theStatus != null
                ? "SELECT COUNT(a) FROM AnalysisResult a WHERE a.reviewStatus = :theStatus"
                : "SELECT COUNT(a) FROM AnalysisResult a";
        TypedQuery<Long> theQuery = entityManager.createQuery(jpql, Long.class);
        if (theStatus != null) {
            theQuery.setParameter("theStatus", theStatus);
        }
        Long result = theQuery.getSingleResult();
        return result != null ? result : 0L;
    }

    @Override
    public AnalysisResult findByIdWithSnippet(int theId) {
        return entityManager.createQuery(
                        "SELECT a FROM AnalysisResult a JOIN FETCH a.snippet WHERE a.id = :theId",
                        AnalysisResult.class)
                .setParameter("theId", theId)
                .getResultStream()
                .findFirst()
                .orElse(null);
    }

    @Override
    public Map<ReviewStatus, Long> countByReviewStatus() {
        List<Object[]> rows = entityManager.createQuery(
                        "SELECT a.reviewStatus, COUNT(a) FROM AnalysisResult a GROUP BY a.reviewStatus",
                        Object[].class)
                .getResultList();
        Map<ReviewStatus, Long> counts = new EnumMap<>(ReviewStatus.class);
        for (Object[] row : rows) {
            ReviewStatus status = (ReviewStatus) row[0];
            if (status != null) {
                long count = row[1] != null ? ((Number) row[1]).longValue() : 0L;
                counts.put(status, count);
            }
        }
        return counts;
    }

    @Override
    public List<String> findAllDetectedSmells() {
        return entityManager.createQuery(
                        "SELECT a.detectedSmells FROM AnalysisResult a WHERE a.detectedSmells IS NOT NULL",
                        String.class)
                .getResultList();
    }
}
