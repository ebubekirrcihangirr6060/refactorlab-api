package com.refactorlab.api.common;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

// Martin Fowler refactoring kataloğu + SQL optimizasyon kılavuzunun bellek içi bilgi bankası.
// @Component DEĞİL: AppConfig içinde @Bean + @Lazy ile tanımlanır.
public class RefactoringCatalog {

    private static final Logger logger = LoggerFactory.getLogger(RefactoringCatalog.class);

    // koku adı -> {teknik, modernizasyon ipucu, örnek}
    private final Map<String, String[]> entries = new LinkedHashMap<>();

    public RefactoringCatalog() {
        logger.info(">>> RefactoringCatalog constructor calisti (@Lazy: ilk kullanimda olusur)");
    }

    // Bean oluşturulduktan sonra bir kez çalışır: kataloğu yükler
    @PostConstruct
    public void loadCatalog() {
        entries.put("Long Method", new String[]{
                "Extract Method",
                "Split the method into small, well-named methods that each do one thing.",
                "// Once:\nvoid processOrder(Order o) { /* 40+ lines: validate, price, save */ }\n// Sonra:\nvoid processOrder(Order o) { validate(o); calculateTotal(o); save(o); }"
        });
        entries.put("Deeply Nested Conditionals", new String[]{
                "Replace Nested Conditional with Guard Clauses",
                "Return early for edge cases so the main path is not nested.",
                "// Once:\nif (user != null) { if (user.isActive()) { process(user); } }\n// Sonra:\nif (user == null || !user.isActive()) return;\nprocess(user);"
        });
        entries.put("Complex Conditional", new String[]{
                "Decompose Conditional / Replace Conditional with Polymorphism",
                "Move each branch into its own method or strategy class.",
                "// Once:\nif (type.equals(\"VIP\")) { return p * 0.8; } else if (type.equals(\"STD\")) { return p; }\n// Sonra:\nreturn discountStrategyFor(type).apply(p);"
        });
        entries.put("Long Parameter List", new String[]{
                "Introduce Parameter Object",
                "Group related parameters into a small value object.",
                "// Once:\nvoid createUser(String name, String email, String city, String zip, String phone) {}\n// Sonra:\nvoid createUser(UserRegistrationRequest request) {}"
        });
        entries.put("Magic Number", new String[]{
                "Replace Magic Number with Symbolic Constant",
                "Declare a named static final constant.",
                "// Once:\nif (price > 100) { total += price * 0.9; }\n// Sonra:\nprivate static final double DISCOUNT_THRESHOLD = 100;\nprivate static final double DISCOUNT_RATE = 0.9;\nif (price > DISCOUNT_THRESHOLD) { total += price * DISCOUNT_RATE; }"
        });
        entries.put("Swallowed Exception", new String[]{
                "Replace Error Code with Exception",
                "Log or rethrow; never leave a catch block empty.",
                "// Once:\ntry { parse(input); } catch (Exception e) { }\n// Sonra:\ntry { parse(input); } catch (Exception e) { logger.error(\"Parse failed\", e); throw e; }"
        });
        entries.put("Duplicated Code", new String[]{
                "Extract Method / Pull Up Method",
                "Move the repeated lines into one shared method.",
                "// Once:\ndouble a = subtotal1 * 1.18 + shipping;\ndouble b = subtotal2 * 1.18 + shipping;\n// Sonra:\ndouble a = calculateGrandTotal(subtotal1, shipping);\ndouble b = calculateGrandTotal(subtotal2, shipping);"
        });
        entries.put("N+1 Query", new String[]{
                "JOIN FETCH / Batch Fetching",
                "Load the related data with one JOIN FETCH query instead of one query per item.",
                "// Once:\nfor (Order o : orders) { List<Item> items = itemDao.findByOrder(o.getId()); }\n// Sonra:\nList<Order> orders = em.createQuery(\"SELECT o FROM Order o JOIN FETCH o.items\", Order.class).getResultList();"
        });
        entries.put("Select Star", new String[]{
                "Select Only Needed Columns",
                "List the needed columns explicitly to reduce I/O.",
                "-- Once:\nSELECT * FROM customer WHERE id = ?;\n-- Sonra:\nSELECT id, name, email FROM customer WHERE id = ?;"
        });
        entries.put("Leading Wildcard Like", new String[]{
                "Use Full-Text Index / Prefix Search",
                "Avoid LIKE '%x'; use a FULLTEXT index or prefix search 'x%'.",
                "-- Once:\nSELECT id, name FROM customer WHERE name LIKE '%ali%';\n-- Sonra:\nSELECT id, name FROM customer WHERE name LIKE 'ali%'; -- veya FULLTEXT MATCH(name) AGAINST('ali')"
        });
        entries.put("Function On Indexed Column", new String[]{
                "Make Predicate SARGable",
                "Do not wrap the indexed column in a function; compare with a range instead.",
                "-- Once:\nSELECT id FROM orders WHERE YEAR(created_at) = 2025;\n-- Sonra:\nSELECT id FROM orders WHERE created_at >= '2025-01-01' AND created_at < '2026-01-01';"
        });
        entries.put("Nested In Subquery", new String[]{
                "Replace Subquery with JOIN / EXISTS",
                "Rewrite IN (SELECT ...) as a JOIN or EXISTS.",
                "-- Once:\nSELECT id, name FROM customer WHERE id IN (SELECT customer_id FROM orders);\n-- Sonra:\nSELECT c.id, c.name FROM customer c WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id);"
        });
        entries.put("Unbounded Update Or Delete", new String[]{
                "Add WHERE Clause",
                "Always restrict UPDATE/DELETE with a WHERE condition.",
                "-- Once:\nDELETE FROM orders;\n-- Sonra:\nDELETE FROM orders WHERE status = 'CANCELLED' AND created_at < '2024-01-01';"
        });
        entries.put("Too Many Joins", new String[]{
                "Denormalize / Split Query",
                "Split the query or add a read model for the report.",
                "-- Once:\nSELECT ... FROM a JOIN b ... JOIN c ... JOIN d ... JOIN e ...;\n-- Sonra:\n-- Sorguyu bolun veya rapor icin ozet (read model / materialized view) tablo kullanin."
        });
        entries.put("Or Chain", new String[]{
                "Replace OR Chain with IN",
                "Use column IN (...) so the index can be used.",
                "-- Once:\nSELECT id FROM orders WHERE status = 'NEW' OR status = 'PAID' OR status = 'SHIPPED' OR status = 'DONE';\n-- Sonra:\nSELECT id FROM orders WHERE status IN ('NEW', 'PAID', 'SHIPPED', 'DONE');"
        });
        entries.put("Missing Filter", new String[]{
                "Add Pagination / WHERE",
                "Add a WHERE filter or LIMIT to avoid reading the whole table.",
                "-- Once:\nSELECT id, title FROM code_snippet;\n-- Sonra:\nSELECT id, title FROM code_snippet WHERE language = 'JAVA' ORDER BY id DESC LIMIT 50;"
        });
        logger.info(">>> @PostConstruct: RefactoringCatalog {} kayit ile yuklendi", entries.size());
    }

    // Uygulama kapanırken bir kez çalışır: kaynakları temizler
    @PreDestroy
    public void clearCatalog() {
        entries.clear();
        logger.info(">>> @PreDestroy: RefactoringCatalog temizlendi");
    }

    public String getTechnique(String theSmellName) {
        String[] theEntry = entries.get(theSmellName);
        return theEntry == null ? null : theEntry[0];
    }

    public String getHint(String theSmellName) {
        String[] theEntry = entries.get(theSmellName);
        return theEntry == null ? null : theEntry[1];
    }

    public String getExample(String theSmellName) {
        String[] theEntry = entries.get(theSmellName);
        return theEntry == null || theEntry.length < 3 ? null : theEntry[2];
    }

    public Map<String, String[]> getEntries() {
        return entries;
    }
}
