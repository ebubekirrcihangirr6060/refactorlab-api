package com.refactorlab.api.service;

import com.refactorlab.api.dao.AnalysisResultDAO;
import com.refactorlab.api.dao.CodeSnippetDAO;
import com.refactorlab.api.dto.CodeSnippetMapper;
import com.refactorlab.api.dto.CodeSnippetResponse;
import com.refactorlab.api.dto.PageResponse;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.rest.CodeSnippetNotFoundException;
import com.refactorlab.api.rest.InvalidRequestException;
import com.refactorlab.api.rest.SnippetAccessDeniedException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CodeSnippetServiceImpl implements CodeSnippetService {

    // Kod içine gömülü istem enjeksiyonu (prompt injection) kalıpları; \b: "contact as" gibi normal kod yakalanmaz
    private static final Pattern PROMPT_INJECTION = Pattern.compile(
            "\\b("
                    + "ignore\\s+(all\\s+)?previous\\s+instructions"
                    + "|disregard\\s+the\\s+above"
                    + "|you\\s+are\\s+now"
                    + "|system\\s+prompt"
                    + "|act\\s+as"
                    + "|[oöOÖ]ncek[iıİI]\\s+(?:t[uüUÜ]m\\s+)?tal[iıİI]matlar[iıİI]\\s+yok\\s+say"
                    + "|s[iıİI]stem\\s+[iıİI]stem[iıİI]"
                    + "|tal[iıİI]matlar[iıİI]\\s+unut"
                    + ")\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private static final Map<String, String> SORT_FIELD_MAP = Map.of(
            "id", "id",
            "title", "title",
            "language", "language",
            "createdAt", "createdAt"
    );

    private static final Set<String> ALLOWED_LANGUAGES = Set.of(
            "JAVA", "SQL", "JPQL", "KOTLIN", "CSHARP", "PYTHON"
    );

    private static final Set<String> ALLOWED_COMPLEXITIES = Set.of(
            "LOW", "MEDIUM", "HIGH"
    );

    private static final int MAX_BOTTLENECK_LENGTH = 50;

    // PATCH beyaz listesi: id, ownerUsername, createdAt ve bilinmeyen alanlar reddedilir
    private static final Set<String> PATCHABLE_FIELDS = Set.of(
            "title", "language", "sourceCode", "complexityLevel", "bottleneckType"
    );

    private final CodeSnippetDAO codeSnippetDAO;
    private final AnalysisResultDAO analysisResultDAO;
    private final JsonMapper jsonMapper;
    private final Validator validator;
    private final int maxCodeLength;

    // Tüm bağımlılıklar constructor ile; özel ayar @Value ile constructor parametresine alınır
    public CodeSnippetServiceImpl(CodeSnippetDAO theCodeSnippetDAO,
                                  AnalysisResultDAO theAnalysisResultDAO,
                                  JsonMapper theJsonMapper,
                                  Validator theValidator,
                                  @Value("${refactorlab.analysis.max-code-length}") int theMaxCodeLength) {
        codeSnippetDAO = theCodeSnippetDAO;
        analysisResultDAO = theAnalysisResultDAO;
        jsonMapper = theJsonMapper;
        validator = theValidator;
        maxCodeLength = theMaxCodeLength;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CodeSnippet> findAll() {
        return codeSnippetDAO.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CodeSnippet> findByLanguage(String theLanguage) {
        if (theLanguage == null || theLanguage.isBlank()) {
            throw new InvalidRequestException("Dil parametresi (language) zorunludur.");
        }
        return codeSnippetDAO.findByLanguage(theLanguage.trim().toUpperCase(Locale.ROOT));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<CodeSnippetResponse> findPage(int page, int size, String sort, String direction,
                                                      String language, String complexity, String bottleneck) {
        if (page < 0) {
            throw new InvalidRequestException("Sayfa numarası (page) 0 veya daha büyük olmalıdır.");
        }
        if (size < 1 || size > 100) {
            throw new InvalidRequestException("Sayfa boyutu (size) 1 ile 100 arasında olmalıdır.");
        }
        if ((long) page * size > Integer.MAX_VALUE) {
            throw new InvalidRequestException("Sayfa ofseti izin verilen sınırı aşıyor.");
        }
        String effectiveSort = (sort == null || sort.isBlank()) ? "id" : sort;
        String sortField = SORT_FIELD_MAP.get(effectiveSort);
        if (sortField == null) {
            throw new InvalidRequestException("Geçersiz sıralama alanı (sort): '" + sort + "'. İzin verilen değerler: id, title, language, createdAt.");
        }
        String effectiveDirection = (direction == null || direction.isBlank()) ? "asc" : direction;
        boolean asc;
        if ("asc".equalsIgnoreCase(effectiveDirection)) {
            asc = true;
        } else if ("desc".equalsIgnoreCase(effectiveDirection)) {
            asc = false;
        } else {
            throw new InvalidRequestException("Geçersiz sıralama yönü (direction): '" + direction + "'. İzin verilen değerler: asc, desc.");
        }
        String normalizedLanguage = null;
        if (language != null && !language.isBlank()) {
            normalizedLanguage = language.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_LANGUAGES.contains(normalizedLanguage)) {
                throw new InvalidRequestException(
                        "Geçersiz dil (language): '" + language + "'. İzin verilen değerler: JAVA, SQL, JPQL, KOTLIN, CSHARP, PYTHON.");
            }
        }
        String normalizedComplexity = null;
        if (complexity != null && !complexity.isBlank()) {
            normalizedComplexity = complexity.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_COMPLEXITIES.contains(normalizedComplexity)) {
                throw new InvalidRequestException(
                        "Geçersiz karmaşıklık seviyesi (complexity): '" + complexity + "'. İzin verilen değerler: LOW, MEDIUM, HIGH.");
            }
        }
        String normalizedBottleneck = null;
        if (bottleneck != null && !bottleneck.isBlank()) {
            normalizedBottleneck = bottleneck.trim();
            if (normalizedBottleneck.length() > MAX_BOTTLENECK_LENGTH) {
                throw new InvalidRequestException(
                        "Darboğaz filtresi (bottleneck) en fazla " + MAX_BOTTLENECK_LENGTH + " karakter olabilir.");
            }
        }
        int offset = page * size;
        long totalElements = codeSnippetDAO.count(normalizedLanguage, normalizedComplexity, normalizedBottleneck);
        int totalPages = totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
        List<CodeSnippetResponse> content = codeSnippetDAO.findPage(
                        normalizedLanguage, normalizedComplexity, normalizedBottleneck, sortField, asc, offset, size)
                .stream()
                .map(CodeSnippetMapper::toResponse)
                .toList();
        return new PageResponse<>(content, page, size, totalElements, totalPages);
    }

    @Override
    @Transactional(readOnly = true)
    public CodeSnippet findById(int theId) {
        CodeSnippet theSnippet = codeSnippetDAO.findById(theId);
        if (theSnippet == null) {
            throw new CodeSnippetNotFoundException("Code snippet id not found - " + theId);
        }
        return theSnippet;
    }

    @Override
    @Transactional
    public CodeSnippet save(CodeSnippet theSnippet, String theOwnerUsername) {
        validateSourceCode(theSnippet.getSourceCode());
        theSnippet.setOwnerUsername(theOwnerUsername);
        theSnippet.setCreatedAt(LocalDateTime.now());
        codeSnippetDAO.save(theSnippet);           // persist -> üretilen id nesneye yazılır
        return theSnippet;
    }

    // PUT: tam güncelleme (tüm alanlar gövdeden gelir)
    @Override
    @Transactional
    public CodeSnippet update(int theId, CodeSnippet theSnippet) {
        CodeSnippet theDbSnippet = findById(theId);  // yoksa 404
        verifyOwnership(theDbSnippet);
        validateSourceCode(theSnippet.getSourceCode());
        theSnippet.setId(theId);                     // id URL'den gelir
        theSnippet.setOwnerUsername(theDbSnippet.getOwnerUsername());
        theSnippet.setCreatedAt(theDbSnippet.getCreatedAt());
        return codeSnippetDAO.update(theSnippet);
    }

    // PATCH: sadece gönderilen alanlar değişir, diğerleri korunur
    @Override
    @Transactional
    public CodeSnippet patch(int theId, Map<String, Object> thePatchPayload) {
        if (thePatchPayload.containsKey("id")) {
            throw new InvalidRequestException("Code snippet id not allowed in request body - " + theId);
        }
        if (thePatchPayload.containsKey("ownerUsername") || thePatchPayload.containsKey("createdAt")) {
            throw new InvalidRequestException("ownerUsername and createdAt cannot be changed");
        }
        if (!PATCHABLE_FIELDS.containsAll(thePatchPayload.keySet())) {
            throw new InvalidRequestException("Only these fields can be patched: title, language, sourceCode, complexityLevel, bottleneckType");
        }
        CodeSnippet theDbSnippet = findById(theId);
        verifyOwnership(theDbSnippet);
        // Kopya üzerinde doğrula: geçersiz istek yönetilen entity'ye hiç dokunmaz
        CodeSnippet theCandidate = new CodeSnippet(theDbSnippet.getTitle(), theDbSnippet.getLanguage(),
                theDbSnippet.getSourceCode(), theDbSnippet.getComplexityLevel(), theDbSnippet.getBottleneckType());
        theCandidate.setId(theDbSnippet.getId());
        theCandidate.setOwnerUsername(theDbSnippet.getOwnerUsername());
        theCandidate.setCreatedAt(theDbSnippet.getCreatedAt());
        CodeSnippet thePatchedSnippet = jsonMapper.updateValue(theCandidate, thePatchPayload);
        validateEntity(thePatchedSnippet);
        validateSourceCode(thePatchedSnippet.getSourceCode());
        return codeSnippetDAO.update(thePatchedSnippet);
    }

    // Önce bağlı analizler, sonra snippet silinir: ikisi tek transaction içinde
    @Override
    @Transactional
    public void deleteById(int theId) {
        findById(theId);  // yoksa 404
        analysisResultDAO.deleteBySnippetId(theId);
        codeSnippetDAO.deleteById(theId);
    }

    // İş kuralı: kod boyutu sınırı (@Value ayarı) ve prompt injection kontrolü
    private void validateSourceCode(String theSourceCode) {
        if (theSourceCode == null) {
            return;
        }
        if (theSourceCode.length() > maxCodeLength) {
            throw new InvalidRequestException("sourceCode is too long - max " + maxCodeLength + " characters");
        }
        Matcher theMatcher = PROMPT_INJECTION.matcher(theSourceCode);
        if (theMatcher.find()) {
            throw new InvalidRequestException("sourceCode contains a suspicious instruction: '" + theMatcher.group().trim() + "'");
        }
    }

    public static void requireOwnerOrReviewer(CodeSnippet theSnippet, String theDeniedMessage) {
        Authentication theAuth = SecurityContextHolder.getContext().getAuthentication();
        if (theAuth == null || !theAuth.isAuthenticated()) {
            throw new SnippetAccessDeniedException(theDeniedMessage);
        }
        boolean isReviewer = theAuth.getAuthorities() != null
                && theAuth.getAuthorities().stream().anyMatch(a -> "ROLE_REVIEWER".equals(a.getAuthority()));
        if (!isReviewer
                && (theSnippet.getOwnerUsername() == null || !theSnippet.getOwnerUsername().equals(theAuth.getName()))) {
            throw new SnippetAccessDeniedException(theDeniedMessage);
        }
    }

    private void verifyOwnership(CodeSnippet theSnippet) {
        requireOwnerOrReviewer(theSnippet, "Bu kod parcasini yalnizca sahibi veya REVIEWER degistirebilir.");
    }

    // PATCH sonrası Bean Validation kurallarını elle uygular
    private void validateEntity(CodeSnippet theSnippet) {
        Set<ConstraintViolation<CodeSnippet>> theViolations = validator.validate(theSnippet);
        if (!theViolations.isEmpty()) {
            String theMessage = theViolations.stream()
                    .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                    .collect(Collectors.joining("; "));
            throw new InvalidRequestException("Validation failed - " + theMessage);
        }
    }
}
