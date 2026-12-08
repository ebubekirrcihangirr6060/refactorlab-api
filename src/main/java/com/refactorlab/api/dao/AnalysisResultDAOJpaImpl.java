package com.refactorlab.api.dao;

import com.refactorlab.api.entity.AnalysisResult;
import com.refactorlab.api.entity.ReviewStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.List;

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
                "FROM AnalysisResult ORDER BY id DESC", AnalysisResult.class);
        return theQuery.getResultList();
    }

    @Override
    public List<AnalysisResult> findByStatus(ReviewStatus theStatus) {
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(
                "FROM AnalysisResult WHERE reviewStatus = :theStatus ORDER BY id DESC", AnalysisResult.class);
        theQuery.setParameter("theStatus", theStatus);
        return theQuery.getResultList();
    }

    @Override
    public List<AnalysisResult> findBySnippetId(int theSnippetId) {
        TypedQuery<AnalysisResult> theQuery = entityManager.createQuery(
                "FROM AnalysisResult WHERE snippet.id = :theData ORDER BY id DESC", AnalysisResult.class);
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
                ? "SELECT a FROM AnalysisResult a WHERE a.reviewStatus = :theStatus ORDER BY a.id DESC"
                : "SELECT a FROM AnalysisResult a ORDER BY a.id DESC";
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
}
