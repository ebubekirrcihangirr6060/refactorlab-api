package com.refactorlab.api.config;

import com.refactorlab.api.dao.RefactoringRuleDAO;
import com.refactorlab.api.entity.CodeSnippet;
import com.refactorlab.api.entity.RefactoringRule;
import com.refactorlab.api.service.CodeSnippetService;
import com.refactorlab.api.service.RefactoringRuleService;
import com.refactorlab.api.service.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Uygulama ilk açıldığında örnek kullanıcıları ve verileri oluşturur (varsa dokunmaz).
// Böylece farklı bilgisayarda ek SQL çalıştırmadan proje denenebilir.
@Configuration
public class DataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final boolean seedDemoUsers;
    private final String adminUsername;
    private final String adminPassword;

    public DataInitializer(
            @Value("${refactorlab.seed.demo-users:false}") boolean theSeedDemoUsers,
            @Value("${refactorlab.admin.username:}") String theAdminUsername,
            @Value("${refactorlab.admin.password:}") String theAdminPassword) {
        seedDemoUsers = theSeedDemoUsers;
        adminUsername = theAdminUsername;
        adminPassword = theAdminPassword;
    }

    @Bean
    public CommandLineRunner seedData(UserService theUserService,
                                      RefactoringRuleDAO theRuleDAO,
                                      RefactoringRuleService theRuleService,
                                      CodeSnippetService theSnippetService) {
        return runner -> {
            if (seedDemoUsers) {
                // Örnek kullanıcılar (parola: test123, Argon2id ile hash'lenir)
                theUserService.createUserIfMissing("viewer", "test123", "ROLE_VIEWER");
                theUserService.createUserIfMissing("developer", "test123", "ROLE_VIEWER", "ROLE_DEVELOPER");
                theUserService.createUserIfMissing("reviewer", "test123", "ROLE_VIEWER", "ROLE_DEVELOPER", "ROLE_REVIEWER");
            } else if (hasText(adminUsername) && hasText(adminPassword)) {
                String theTrimmedUsername = adminUsername.trim();
                theUserService.createUserIfMissing(
                        theTrimmedUsername,
                        adminPassword,
                        "ROLE_VIEWER", "ROLE_DEVELOPER", "ROLE_REVIEWER");
                log.info("Başlangıç REVIEWER kullanıcısı hazırlandı: {}", theTrimmedUsername);
            } else {
                log.warn("Demo kullanıcı ekleme kapalı ve ADMIN_USERNAME/ADMIN_PASSWORD tanımlı değil; başlangıç kullanıcısı oluşturulmadı.");
            }

            // Örnek kurallar ve kod parçaları sadece kendi tabloları boşsa eklenir (tekrar eklenmez)
            if (theRuleDAO.count() == 0) {
                theRuleService.save(new RefactoringRule("Long Method", "Bloaters", "Extract Method",
                        "Methods longer than ~30 lines should be split.",
                        "// Once:\nvoid processOrder(Order o) { /* 40+ lines: validate, price, save */ }\n// Sonra:\nvoid processOrder(Order o) { validate(o); calculateTotal(o); save(o); }"));
                theRuleService.save(new RefactoringRule("Long Parameter List", "Bloaters", "Introduce Parameter Object",
                        "More than 4 parameters should be grouped.",
                        "// Once:\nvoid createUser(String name, String email, String city, String zip, String phone) {}\n// Sonra:\nvoid createUser(UserRegistrationRequest request) {}"));
                theRuleService.save(new RefactoringRule("N+1 Query", "Performance", "JOIN FETCH",
                        "One query per loop item must be replaced with a single fetch join.",
                        "// Once:\nfor (Order o : orders) { List<Item> items = itemDao.findByOrder(o.getId()); }\n// Sonra:\nList<Order> orders = em.createQuery(\"SELECT o FROM Order o JOIN FETCH o.items\", Order.class).getResultList();"));
                theRuleService.save(new RefactoringRule("Select Star", "SQL", "Select Only Needed Columns",
                        "SELECT * reads unnecessary columns.",
                        "-- Once:\nSELECT * FROM customer WHERE id = ?;\n-- Sonra:\nSELECT id, name, email FROM customer WHERE id = ?;"));
            }

            if (theSnippetService.findAll().isEmpty()) {
                theSnippetService.save(new CodeSnippet("Legacy order total",
                        "JAVA",
                        "public double total(List<Order> orders) {\n"
                                + "    double t = 0;\n"
                                + "    for (Order o : orders) {\n"
                                + "        for (Item i : itemDao.findByOrder(o.getId())) {\n"
                                + "            if (i.getPrice() > 100) { t += i.getPrice() * 0.9; } else { t += i.getPrice(); }\n"
                                + "        }\n"
                                + "    }\n"
                                + "    return t;\n"
                                + "}",
                        "HIGH", "N+1 Query"), "developer");
                theSnippetService.save(new CodeSnippet("Customer report query",
                        "SQL",
                        "SELECT * FROM customer WHERE UPPER(name) LIKE '%ALI%' AND id IN (SELECT customer_id FROM orders)",
                        "MEDIUM", "Full Table Scan"), "developer");
            }
        };
    }

    private static boolean hasText(String theValue) {
        return theValue != null && !theValue.isBlank();
    }
}
