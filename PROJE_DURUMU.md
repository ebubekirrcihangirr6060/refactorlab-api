# PROJE DURUMU — Yapay zekâ / ekip devir dosyası

> **Bu projede çalışacak her yapay zekâ (ChatGPT, Gemini, Antigravity, Copilot…) ve ekip üyesi önce bu dosyayı okumalıdır.**
> Ders: Sunucu Uygulama. Teslim: 10 Kasım 17:00 (her geç saat −5 puan). Sunum: 11 Kasım, hocanın odasında canlı gösterim. (Tarihsel bilgi.)
> **Güncel durum (2026-12-12):** Proje artık canlıda: https://efactorlab.web.app — kurulum ve dağıtım için `deploy/DEPLOY.md`, bkz. bölüm 8.

## 1. DEĞİŞMEZ KURALLAR (ihlal = puan kaybı)
1. **Lombok YASAK.** Getter/setter/constructor elle yazılır.
2. **Spring Data JPA arayüzleri (`JpaRepository`, `CrudRepository`) ve Spring Data REST YASAK.** Veri erişimi `dao/` paketinde `EntityManager` ile elle yazılır.
3. **Sadece constructor injection.** Alanda `@Autowired` veya setter injection YOK. `@Value` da constructor parametresinde.
4. Akış daima **Controller → Service → DAO → DB**. Controller DB'ye dokunmaz, `@Transactional` sadece Service'te.
5. İsimlendirme ders kataloğundaki gibi: `XxxDAO` + `XxxDAOJpaImpl`, `XxxService` + `XxxServiceImpl`, `XxxRestController`, parametrelerde `theXxx`. Paket adlarını (`entity, dao, service, rest, common, config, security`) değiştirme.
6. Kimlik doğrulama **HTTP Basic** (JWT değil), parolalar **Argon2id**.
7. Gereklilik listesinde olmayan büyük şey ekleme (JWT vb.) — hoca listeyi kontrol ediyor. (Docker, `dto` paketi, inceleme onayı ve Spring AI/RAG hoca geri bildirimiyle eklendi, bkz. bölüm 6 ve 7.)

## 2. Paket yapısı
```
src/main/java/com/refactorlab/api/
  RefactorlabApiApplication.java
  ai/       AiModernizationService, AiModernizationServiceImpl, AiModernizationResponse, LlmModernization
  dto/      CodeSnippetRequest/Response/Mapper, PageResponse, AnalysisResultResponse/Mapper, AnalysisReviewRequest,
            RefactoringRuleRequest/Response/Mapper, StatsResponse
  entity/   CodeSnippet, RefactoringRule, AnalysisResult, ReviewStatus, User, Role
  dao/      *DAO (arayüz) + *DAOJpaImpl (@Repository, EntityManager): CodeSnippet, AnalysisResult, RefactoringRule, User
  service/  *Service (arayüz) + *ServiceImpl (@Service, @Transactional): CodeSnippet, Analysis, RefactoringRule, Stats, User
  rest/     *RestController (CodeSnippet, RefactoringRule, AnalysisReview, AiModernization, Stats),
            *NotFoundException, InvalidRequestException, SnippetAccessDeniedException, AnalysisAlreadyReviewedException,
            DuplicateSmellNameException, RefactorLabErrorResponse, RefactorLabRestExceptionHandler (@RestControllerAdvice)
  common/   AnalysisEngine + JavaCodeSmellEngine(@Primary) + SqlQuerySmellEngine(@Qualifier), RefactoringCatalog, DiffUtil
  config/   AppConfig (@Bean, @Lazy), DataInitializer (örnek veri), OpenApiConfig (Swagger), RefactorLabProperties
            (@ConfigurationProperties, doğrulamalı), RequestIdFilter (X-Request-Id / MDC)
  security/ SecurityConfig (SecurityFilterChain), RefactorLabSecurityErrorHandler (401/403 JSON)
src/main/resources/
  application.properties, application-dev.properties, application-prod.properties
  db/migration/  V1__init.sql, V2__upgrade_existing_schema.sql   (Flyway)
  static/        index.html, app.js, style.css                   (tek sayfa Web Arayüzü)
```

## 3. Gereklilik → Kod eşleştirmesi (sunumda "nerede?" sorusu için)
Yollar `src/main/java/com/refactorlab/api/` altındadır.

| # | Gereklilik | Dosya : satır |
|---|---|---|
| 1 | Spring Boot 4.1.2 | `pom.xml` (parent version) |
| 2 | Spring Data JPA/REST yok | `dao/*DAOJpaImpl.java` — hepsi `EntityManager` |
| 3 | Controller→Service→DAO | `rest/CodeSnippetRestController` → `service/CodeSnippetServiceImpl` → `dao/CodeSnippetDAOJpaImpl` |
| 4 | @RestController | `rest/CodeSnippetRestController.java:38`, `rest/RefactoringRuleRestController.java:33` |
| 5 | Service arayüz + @Service | `service/CodeSnippetService.java` + `CodeSnippetServiceImpl.java:30` |
| 6 | Repository + @Repository + EntityManager | `dao/CodeSnippetDAOJpaImpl.java:15` |
| 7 | Constructor injection | Her sınıfın constructor'ı (ör. `service/AnalysisServiceImpl.java:59`) |
| 8 | @Configuration + @Bean | `config/AppConfig.java:11,15,22` (PasswordEncoder, RefactoringCatalog) |
| 9 | @Lazy | `config/AppConfig.java:23` (bean) + `service/AnalysisServiceImpl.java:63` (enjeksiyon noktası). Konsolda ilk analizde "RefactoringCatalog constructor calisti" logu çıkar |
| 10 | @PostConstruct / @PreDestroy | `common/RefactoringCatalog.java:25` / `:111` |
| 11 | Çoklu impl + @Primary/@Qualifier | `common/JavaCodeSmellEngine.java:18` (@Primary), `common/SqlQuerySmellEngine.java:16` (@Qualifier), kullanımı `service/AnalysisServiceImpl.java:45,85-86` (`List<AnalysisEngine>` + `supports(language)` ile dile göre seçim) |
| 12 | @Value → constructor parametresi | `service/CodeSnippetServiceImpl.java:80` (`refactorlab.analysis.max-code-length`, `application.properties`) |
| 13 | Actuator health + info | `application.properties` (`info.app.*`) → `/actuator/health`, `/actuator/info` |
| 14 | Actuator koruması | `security/SecurityConfig.java:41` (`/actuator/**` → REVIEWER; health/info açık) |
| 15 | MySQL kalıcı | Flyway göçleri `db/migration/V1__init.sql`, `V2__...sql`; `application-dev/prod.properties` (`ddl-auto=validate`) |
| 16 | @Entity @Table @Column, no-arg ctor, @Id @GeneratedValue(IDENTITY) | `entity/*.java` |
| 17 | persist / find / JPQL liste / merge / remove | `dao/CodeSnippetDAOJpaImpl.java:35,41,47,63,69-71` |
| 18 | Parametreli JPQL + setParameter | `dao/CodeSnippetDAOJpaImpl.java:54-56` (`findByLanguage`) |
| 19 | @Transactional (Spring) Service'te | `service/CodeSnippetServiceImpl.java:176,187,200,227` (yazma; okuma `readOnly` 89,95,104,166) |
| 20 | GET liste + tek (@PathVariable) | `rest/CodeSnippetRestController.java:52,72` |
| 21 | POST, id yok sayılır | `rest/CodeSnippetRestController.java:80` (`CodeSnippetRequest` DTO'sunda id yok; kural ucunda `RefactoringRuleRestController.java:65`, `RefactoringRuleRequest` DTO'sunda id yok) |
| 22 | PUT tam güncelleme | `rest/CodeSnippetRestController.java:90` |
| 23 | PATCH kısmi, id engelli | `rest/CodeSnippetRestController.java:100` → `service/CodeSnippetServiceImpl.java:200-222` (JsonMapper.updateValue) |
| 24 | DELETE | `rest/CodeSnippetRestController.java:112` |
| 25 | @RequestBody + Jackson | Controller metotları |
| 26 | Global exception handler | `rest/RefactorLabRestExceptionHandler.java:21` |
| 27 | Custom exception + ortak JSON hata modeli | `rest/CodeSnippetNotFoundException`, `InvalidRequestException`, `RefactorLabErrorResponse` (status, message, timeStamp) |
| 28 | 404 / 400 (ayrıca 403/409) | `RefactorLabRestExceptionHandler` |
| 29 | SecurityFilterChain + HTTP Basic | `security/SecurityConfig.java:31` |
| 30 | Kullanıcı/rol DB'de | `entity/User`, `entity/Role`, `security/SecurityConfig.java:21` (JdbcUserDetailsManager) |
| 31 | Argon2id | `config/AppConfig.java:17`, `users.password` VARCHAR(255) |
| 32 | Okuma/yazma/silme farklı yetki, PATCH=güncelleme | `security/SecurityConfig.java:55-59` (GET=VIEWER, POST/PUT/PATCH=DEVELOPER, DELETE=REVIEWER) |
| 33 | 401 / 403 | `security/RefactorLabSecurityErrorHandler.java` |
| 34 | OpenAPI + Swagger UI | `config/OpenApiConfig.java`, `/swagger-ui.html`, `/v3/api-docs` |
| 35 | Çalıştırma rehberi | `README.md` |
| 36 | Postman koleksiyonu | `postman/RefactorLab.postman_collection.json` |

> Satır numaraları kod değişirse kayabilir; değişiklik yapan bu tabloyu güncellesin.

## 4. Durum
- [x] Proje iskeleti, entity, DAO, service, controller, hata yönetimi
- [x] Security (HTTP Basic, Argon2id, roller, 401/403 JSON), Actuator, Swagger
- [x] README, SQL scriptleri, Postman koleksiyonu
- [x] Uçtan uca test (CRUD, 400/401/403/404, analiz, actuator, swagger — 9 Kasım geçti)
- [x] GitHub: https://github.com/ebubekirrcihangirr6060/refactorlab-api (GaziFe, Kadircelik-stack davetli)
- [x] Canlıya alma (2026-12-12): Firebase Hosting + Cloud Run + TiDB, bkz. bölüm 8
- [x] Kod incelemesi (10 Kasım): prompt-injection yanlış pozitifi, catch-all 500, N+1/SQL motoru yanlış tespitleri, seed tekrarı, Swagger hata modeli + PATCH örneği düzeltildi

## 5. Yeni geliştirici için hızlı başlangıç
1. `README.md` adımlarını uygula (JDK 25, MySQL, `sql/01-create-user.sql`, `mvnw spring-boot:run`).
2. Postman koleksiyonunu import et, sırayla çalıştır.
3. Değişiklik yaparken 1. bölümdeki kurallara uy; bitince bu dosyadaki durum listesini güncelle ve commit et.

## 6. Hoca geri bildirimi sonrası değişiklikler
- **Bağımlılık:** `spring-boot-starter-data-jpa` kaldırıldı; yerine `spring-boot-hibernate` + `spring-boot-starter-jdbc` (Spring Data sınıf yolunda yok; EntityManager + `@Transactional` aynen çalışır). Test bağımlılığı `spring-boot-starter-test`.
- **Sahiplik kuralı:** DEVELOPER yalnızca kendi kod parçasını PUT/PATCH edebilir, REVIEWER hepsini; aksi halde 403 (`SnippetAccessDeniedException` → `RefactorLabRestExceptionHandler`). Kontrol: `CodeSnippetServiceImpl.verifyOwnership`.
- **DTO katmanı:** `dto/` paketi (`CodeSnippetRequest` doğrulamalı, `CodeSnippetResponse`, `PageResponse<T>`, `CodeSnippetMapper`). Snippet ve analiz uçları entity yerine DTO döner (analiz yanıtı `AnalysisResultResponse`: iç içe snippet yerine `snippetId`); `GET /api/snippets?language=` bilinmeyen dili 400 ile reddeder; id/ownerUsername/createdAt istemciden alınmaz.
- **Sayfalama:** `GET /api/snippets?page&size&sort&direction&language`. size 1-100, sort beyaz liste (id/title/language/createdAt), direction asc/desc; hatalı değer 400. DAO'da JPQL sıralaması beyaz listeden, dil filtresi parametreli; eşit değerlerde tutarlılık için ikincil `id` sıralaması.
- **modernizedExample:** analiz sonucuna ve `RefactoringRule`a eklendi (DB kuralı varsa o, yoksa `RefactoringCatalog` örneği). `sql/02-refactorlab-schema.sql` güncellendi.
- **Profiller / Docker:** `application-dev.properties` ve `application-prod.properties` (ikisi de Flyway + `ddl-auto=validate`; güncel durum bölüm 8), `Dockerfile` (çok aşamalı, JDK 25), `docker-compose.yml` (MySQL 8.4 + uygulama; şema Flyway ile kurulur).
- **Testler:** `src/test` altında Mockito birim testleri (servis, mapper, analiz) ve `@WebMvcTest` güvenlik dilimi (401/403/400). Postman koleksiyonu PageResponse şekline ve yeni 400/403 senaryolarına göre güncellendi.
- **Gelişmiş snippet filtreleri (Tamamlandı):** `GET /api/snippets` ucuna `complexity` (`LOW`/`MEDIUM`/`HIGH`, geçersiz → 400) ve `bottleneck` (analiz `detectedSmells` alanında metin eşleşmesi, en fazla 50 karakter, aksi → 400) filtreleri eklendi.
- **İnceleme onayı / Reviewer approval (Tamamlandı):** `AnalysisResult` üzerine `reviewStatus` (`PENDING`/`APPROVED`/`REJECTED`), `reviewedBy`, `reviewedAt`, `reviewComment` alanları eklendi. `GET /api/analyses?status=` (VIEWER; geçersiz → 400) ve `PATCH /api/analyses/{id}/review` (`{"status":"APPROVED|REJECTED","comment":"..."}`, yalnızca REVIEWER; `PENDING` → 400, DEVELOPER → 403, olmayan id → 404) uçları eklendi.
- **Spring AI + RAG (Tamamlandı):** `POST /api/snippets/{id}/ai-modernization` (DEVELOPER) ucu eklendi (detaylar bölüm 7). Postman koleksiyonuna "Inceleme ve AI" klasörü eklendi.
- **Son eksikler (2026-12-22):** Kural uçları da DTO kullanır (`RefactoringRuleRequest/Response`); PATCH yalnızca izinli alanları kabul eder (diğerleri 400); yinelenen `smellName` 409 döner (iç id sızdırmaz); 201 yanıtlarında `Location` başlığı var; `/actuator/**` güvenlik dilim testi eklendi; `pom.xml` sürümü 1.0.0 (`info.app.version` buradan gelir). Hocanın listesinde açık kalan tek konu vektör veritabanı (bkz. bölüm 7).

## 7. Spring AI / RAG (uygulandı)
1. **ChatClient ve yapılandırılmış çıktı:** Spring AI **2.1.0** + Google GenAI (Gemini) kullanılır (`AiModernizationRestController` → `AiModernizationServiceImpl`). `ChatClient` çağrısı `.entity(LlmModernization.class)` ile yapılandırılmış çıktı üretir (`POST /api/snippets/{id}/ai-modernization`, DEVELOPER).
2. **RAG bağlamı (anahtar kelime tabanlı):** Tespit edilen kod kokuları için MySQL `refactoring_rule` tablosundaki kurallar ve `RefactoringCatalog` örnekleri çekilip prompt'a enjekte edilir (`refactorlab.ai.max-context-rules=5`).
3. **Prompt-injection koruması:** `CodeSnippetServiceImpl` içindeki mevcut `sourceCode` desen kontrolüne ek olarak, sistem prompt'u rastgele sınır belirteçleri (`<<CODE_...>>`) arasındaki kodu yalnızca veri olarak ele alır, kod içindeki `<code>`/`</code>` etiketlerini etkisizleştirir ve kod içi talimatları yok sayar.
4. **Etkinleştirme ve yedek (fallback):** `AI_CHAT_MODEL=google-genai` ve `GEMINI_API_KEY=...` ortam değişkenleriyle etkinleştirilir (varsayılan model `gemini-2.5-flash`). Değişkenler ayarlı değilse (`AI_CHAT_MODEL=none`) veya çağrı başarısız olursa uç `aiUsed=false` ile kural tabanlı modernize örneklerini döner.
5. **Gelecek çalışma (Vektör deposu):** Mevcut uygulamada vektör veritabanı kullanılmaz (anahtar kelime eşleşmesi ile retrieval yapılır); `SimpleVectorStore` veya `PGVector` tabanlı vektör aramasına geçiş gelecek çalışma olarak bırakılmıştır.

## 8. Canlı ortam (2026-12-12)
- **Adres:** https://efactorlab.web.app (Firebase Hosting) → Cloud Run (`prod` profili) → TiDB (MySQL uyumlu). Dağıtım adımları: `deploy/DEPLOY.md` (gizli değerler `deploy/secrets.env` içinde, repoya/dokümana yazılmaz).
- **Şema:** Flyway göçleri (`db/migration`) şemayı yönetir; `ddl-auto=validate`. Eski `sql/` betikleri yalnızca elle yerel MySQL kurulumu içindir (Docker Compose şemayı Flyway ile kurar).
- **Prod ayarları:** Swagger/api-docs kapalı, actuator yalnız `health,info,metrics`, ECS JSON log, probe grupları açık.
- **Bilinen sınırlar:** Gemini üretimde henüz etkin değil (kural tabanlı yedek çalışır, `aiUsed=false`). Üretimde yalnızca tek admin (REVIEWER) hesabı var; kendi analizini onaylama engeli (403) yüzünden onay demosu için ayrı bir DEVELOPER hesabı gerekir.
- Açık işler ve ilerleme: `YOL_HARITASI.md`.
