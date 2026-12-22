package com.refactorlab.api.service;

import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.rest.DuplicateSmellNameException;
import com.refactorlab.api.rest.InvalidRequestException;
import com.refactorlab.api.rest.RefactoringRuleNotFoundException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RefactoringRuleServiceImpl implements RefactoringRuleService {

    // PATCH beyaz listesi
    private static final Set<String> PATCHABLE_FIELDS = Set.of(
            "smellName", "category", "technique", "description", "modernizedExample"
    );

    private final RefactoringRuleDAO refactoringRuleDAO;
    private final JsonMapper jsonMapper;
    private final Validator validator;

    public RefactoringRuleServiceImpl(RefactoringRuleDAO theRefactoringRuleDAO, JsonMapper theJsonMapper, Validator theValidator) {
        refactoringRuleDAO = theRefactoringRuleDAO;
        jsonMapper = theJsonMapper;
        validator = theValidator;
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefactoringRule> findAll() {
        return refactoringRuleDAO.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefactoringRule> findByCategory(String theCategory) {
        return refactoringRuleDAO.findByCategory(theCategory);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RefactoringRule> findPage(int page, int size, String category) {
        if (page < 0) {
            throw new InvalidRequestException("Sayfa numarası (page) 0 veya daha büyük olmalıdır.");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("Sayfa boyutu (size) 1 ile 100 arasında olmalıdır.");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidRequestException("Sayfa ofseti izin verilen sınırı aşıyor.");
        }
        String normalizedCategory = (category != null && !category.isBlank()) ? category.trim() : null;
        int offset = page * size;
        long totalElements = refactoringRuleDAO.count(normalizedCategory);
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        List<RefactoringRule> content = refactoringRuleDAO.findPage(normalizedCategory, offset, size);
        return new PageResponse<>(content, page, size, totalElements, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public RefactoringRule findById(int theId) {
        RefactoringRule theRule = refactoringRuleDAO.findById(theId);
        if (theRule == null) {
            throw new RefactoringRuleNotFoundException("Refactoring rule id not found - " + theId);
        }
        return theRule;
    }

    @Override
    @Transactional
    public RefactoringRule save(RefactoringRule theRule) {
        checkSmellNameIsUnique(theRule.getSmellName(), 0);
        refactoringRuleDAO.save(theRule);
        return theRule;
    }

    @Override
    @Transactional
    public RefactoringRule update(int theId, RefactoringRule theRule) {
        findById(theId);
        checkSmellNameIsUnique(theRule.getSmellName(), theId);
        theRule.setId(theId);
        return refactoringRuleDAO.update(theRule);
    }

    @Override
    @Transactional
    public RefactoringRule patch(int theId, Map<String, Object> thePatchPayload) {
        if (thePatchPayload.containsKey("id")) {
            throw new InvalidRequestException("Refactoring rule id not allowed in request body - " + theId);
        }
        if (!PATCHABLE_FIELDS.containsAll(thePatchPayload.keySet())) {
            throw new InvalidRequestException("Only these fields can be patched: smellName, category, technique, description, modernizedExample");
        }
        RefactoringRule theExistingRule = findById(theId);
        RefactoringRule theCandidate = new RefactoringRule(
                theExistingRule.getSmellName(),
                theExistingRule.getCategory(),
                theExistingRule.getTechnique(),
                theExistingRule.getDescription(),
                theExistingRule.getModernizedExample());
        theCandidate.setId(theExistingRule.getId());
        RefactoringRule thePatchedRule = jsonMapper.updateValue(theCandidate, thePatchPayload);
        Set<ConstraintViolation<RefactoringRule>> theViolations = validator.validate(thePatchedRule);
        if (!theViolations.isEmpty()) {
            throw new InvalidRequestException("Validation failed - " + theViolations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .collect(Collectors.joining("; ")));
        }
        checkSmellNameIsUnique(thePatchedRule.getSmellName(), theId);
        return refactoringRuleDAO.update(thePatchedRule);
    }

    @Override
    @Transactional
    public void deleteById(int theId) {
        findById(theId);
        refactoringRuleDAO.deleteById(theId);
    }

    // İş kuralı: aynı koku adı için iki kural olamaz
    private void checkSmellNameIsUnique(String theSmellName, int theOwnId) {
        RefactoringRule theExisting = refactoringRuleDAO.findBySmellName(theSmellName);
        if (theExisting != null && theExisting.getId() != theOwnId) {
            throw new DuplicateSmellNameException("A rule for smell '" + theSmellName + "' already exists");
        }
    }
}
