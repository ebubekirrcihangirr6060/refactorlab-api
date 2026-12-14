> **Canlı ortam (2026-12-12):** Uygulama https://efactorlab.web.app adresinde yayında (Firebase Hosting + Cloud Run + TiDB; ayrıntı `deploy/DEPLOY.md`). Gemini üretimde henüz etkin değil (kural tabanlı yedek çalışıyor). Üretimde tek bir admin (REVIEWER) hesabı var; kendi analizini onaylama engeli (403) demoyu bloke ediyor — gösterim için ayrı bir DEVELOPER hesabı açılmalı.

> İşaretler: ✅ yapıldı, 🟡 kısmen, işaretsiz = açık.

## Kritik (mutlaka)
- ✅ (yapıldı) Prod'da `test123` seed hesapları ve `GRANT ALL ON *.*` (doğrulandı) | `DataInitializer` `prod` profilinde de varsayılan `reviewer` oluşturuyor; DB kullanıcısı sınırsız yetkili | `DataInitializer.java`, `docker-compose.yml`, `01-create-user.sql` | S
- ✅ (yapıldı) Prod'da açık Swagger UI ve Actuator `env`/`beans`/`mappings` (doğrulandı) | `application-prod.properties` bu uçları kapatmıyor; API yüzeyi ve ortam bilgileri sızabilir | `application-prod.properties`, `SecurityConfig.java` | S
- ✅ (yapıldı) `<code>` kaçışı ile AI prompt injection (doğrulandı) | `sourceCode` içindeki `</code>` veri sınırını kırıyor; `PROMPT_INJECTION` yalnız 5 İngilizce kalıba bakıyor | `AiModernizationServiceImpl.java`, `CodeSnippetServiceImpl.java` | S
- ✅ (yapıldı) Analiz ve AI uçlarında IDOR / sahiplik kontrolü eksikliği (doğrulandı) | Herhangi bir `DEVELOPER` başkasının snippet'iyle analiz açıp Gemini kotasını tüketebiliyor | `AnalysisServiceImpl.java`, `AiModernizationServiceImpl.java` | S
- ✅ (yapıldı) `AnalysisResult` EAGER/N+1 sorgu ve sınırsız listeler (doğrulandı) | `@ManyToOne` varsayılan `EAGER` her analizde `source_code` çeker; `/api/analyses` ve `/api/rules` sayfasız | `AnalysisResult.java`, `AnalysisResultDAOJpaImpl.java`, `RefactoringRuleRestController.java` | M
- ✅ (yapıldı) Docker Compose'ta AI env eksikliği ve LLM timeout yokluğu (doğrulandı) | `docker-compose.yml` Gemini değişkenlerini aktarmıyor; `ChatClient` timeout ve `max-output-tokens` sınırı yok | `docker-compose.yml`, `application.properties`, `AiModernizationServiceImpl.java` | S

## Faz 1 - Kalite ve güvenlik (yüksek değer, düşük efor)
- ✅ (yapıldı) İnceleme durum makinesi ve self-approval engeli (doğrulandı): `AnalysisServiceImpl.review()` içinde kendi snippet'ini onaylamayı `403`, `PENDING` dışı kararların ezilmesini `409` ile engelle (Efor: S).
- 🟡 (kısmen: snippet PATCH kimlik/sahip alanlarını engelliyor, ancak izinli alan beyaz listesi yok; `RefactoringRuleRestController` hâlâ `@Size`'lı entity kullanıyor, DTO yok) — PATCH beyaz listesi ve `RefactoringRule` DTO ayrımı (doğrulandı): `patch()` akışlarında izinli alan beyaz listesi + kopya doğrulama uygula; `RefactoringRuleRestController`'ı `@Size` sınırlı DTO'ya geçir (Efor: M).
- 🟡 (kısmen: `getSimpleName()` yalnız loglanıyor, DuplicateSmellNameException/409 var ve POST 201 dönüyor; fakat `checkSmellNameIsUnique` hâlâ `InvalidRequestException` (400) fırlatıp iç id'yi mesajda veriyor, `Location` başlığı yok) — Hata sızıntısı temizliği ve REST tutarlılığı (doğrulandı): AI yanıtından `ex.getClass().getSimpleName()` ve `checkSmellNameIsUnique` ID bilgisini çıkar; çakışmada `409`, `POST`'ta `Location`, `DELETE`'te `204` dön (Efor: S).
- ✅ (yapıldı) Koku motoru yanlış pozitifleri ve dil-motor yönlendirmesi (doğrulandı): `JavaCodeSmellEngine`/`SqlQuerySmellEngine`'e yorum-string temizliği ve generic-duyarlı parametre sayacı ekle; `supports(language)` registry ile `PYTHON`/`KOTLIN`/`CSHARP` yönlendirmesini düzelt (Efor: M).
- ✅ (yapıldı) AI çıktı doğrulama, TTL önbellek ve ölü kod temizliği (doğrulandı): Markdown fence temizliği, Big-O doğrulaması ve SHA-256 TTL cache ekle; ölü `snippet == null` dalı ile `"No obvious smell"` kural taramasını kaldır (Efor: S).
- 🟡 (kısmen: motor, review, kural servisi, AI ve `@WebMvcTest` güvenlik testleri mevcut; `/actuator/**` dilim testi bulunamadı) — Birim ve güvenlik dilimi test boşluklarını kapat: `JavaCodeSmellEngineTest`, `SqlQuerySmellEngineTest`, `review()`, `RefactoringRuleServiceImpl`, AI guardrail/prompt testleri ile `/api/rules`, `/api/analyses`, `/actuator/**` `@WebMvcTest` testlerini ekle (Efor: M).

## Faz 2 - Ürün özellikleri (demoda etki yaratır)
- ✅ (yapıldı) AI modernizasyonunu kalıcı analiz ve reviewer akışına bağla (doğrulandı): `POST /api/snippets/{id}/ai-modernization?persist=true` ile LLM sonucunu `AnalysisResult` (`PENDING`, `aiUsed`, `model`) olarak kaydet (Efor: M).
- ✅ (yapıldı) Minimal tek sayfa Web Arayüzü (`static/index.html`): Kod yapıştırma, kural/AI karşılaştırma ve `REVIEWER` onay kuyruğunu HTTP Basic üzerinden tüketen hafif sunum arayüzü ekle (Efor: M).
- 🟡 (kısmen: `/api/stats` ve `GET /api/analyses/{id}` var; `detectedSmells` hâlâ düz string, dizi formatı yok) Teknik borç dashboard ucu (`GET /api/stats`) ve tekil analiz: Dil, karmaşıklık, `reviewStatus` ve sık kokular için JPQL `GROUP BY` özeti, `GET /api/analyses/{id}` ucu ve dizi `detectedSmells` formatı ekle (Efor: M).
- ✅ (yapıldı) Önce/sonra `unifiedDiff` ve kod anlık görüntüsü (doğrulandı): `AnalysisResult`'a `sourceCodeSnapshot` ve `AiModernizationResponse`'a `unifiedDiff` ekleyerek sunumda refactor farkını göster (Efor: M).
- ✅ (yapıldı) Zengin RAG bağlamı ve few-shot prompt (doğrulandı): `SYSTEM_PROMPT`'a dil sadakati + 1 kısa few-shot ekle; `retrieveContext`'te `RefactoringRule.description` ve `RefactoringCatalog.getHint()` alanlarını dahil et (Efor: S).
- 🟡 (kısmen: `GET /api/analyses/{id}/export` Markdown dışa aktarımı var; SSE/`ChatClient.stream()` ucu yok) — Markdown rapor dışa aktarımı ve opsiyonel SSE AI streaming: `GET /api/analyses/{id}/export?format=markdown` ucu ve demo etkisi için `ChatClient.stream()` tabanlı SSE ucu ekle (Efor: M).

## Faz 3 - Operasyon ve olgunluk
- ✅ (yapıldı) Flyway şema göçlerine geçiş (doğrulandı): `spring-boot-starter-flyway` + `flyway-mysql` ekleyip şemayı `V1__init.sql` yap; `dev` ve `prod`'da `ddl-auto=validate` kullanıp `sql/` initdb ikiliğini kaldır (Efor: M).
- ✅ (yapıldı) GitHub Actions CI hattı: `.github/workflows/ci.yml` ile JDK 25 + Maven cache üzerinde push/PR'da `./mvnw -B verify` ve `docker build .` doğrula (Efor: S).
- ✅ (yapıldı) Container healthcheck, probe grupları ve JVM bellek sınırı (doğrulandı): `management.endpoint.health.probes.enabled=true` aç; `docker-compose.yml` ve `Dockerfile`'a `/actuator/health/readiness` healthcheck ve `-XX:MaxRAMPercentage=75.0` ekle (Efor: S).
- ✅ (yapıldı) Yapılandırılmış loglama, `X-Request-Id` MDC ve Micrometer metrikleri (doğrulandı): `prod`'da ECS JSON log, korelasyon filtresi ve `MeterRegistry` ile analiz/AI fallback sayaçları ekle (Efor: S).
- 🟡 (kısmen: `RefactorLabProperties` + `build-info` var, OpenApi sürümü `BuildProperties`'ten geliyor; ancak `pom.xml` 0.0.1-SNAPSHOT iken `info.app.version=1.0.0` — sürüm eşitlenmedi) — Fail-fast yapılandırma doğrulaması ve `build-info` sürümleme (doğrulandı): `@ConfigurationProperties("refactorlab")` + `@Validated` ekle; `build-info` ile `pom.xml`, `/actuator/info` ve `OpenApiConfig` sürümünü eşitle (Efor: S).
- Testcontainers MySQL entegrasyon testi ve uçtan uca demo `README.md`: Gerçek MySQL'de JPQL + Argon2id akışını sına; `README.md`'ye tek akışlı Docker/API/AI demo doğrulaması ekle (Efor: M). 🔴 (açık: Testcontainers bağımlılığı/testi yok; `FlywayMigrationSchemaTest` var ama gerçek MySQL değil. README'de Docker bölümü var, tek akışlı demo doğrulaması ayrıca kontrol edilmeli)

## Bilinçli olarak yapılmayacaklar
- Vektör veritabanı / `SimpleVectorStore` embedding hattı: Kural sayısı az olduğundan deterministik token/katalog eşleştirmesi ders projesi için daha hızlı, sıfır maliyetli ve öngörülebilir.
- Dağıtık rate limiting (Bucket4j/Redis) ve OWASP/SBOM tarama hattı: Tek konteynerli sunumda gereksiz altyapı karmaşıklığı yaratır; timeout, `@Size` ve sahiplik kontrolü yeterli.
- Optimistic locking (`@Version`/`ETag`) ve ayrı `SnippetRevision` tablosu: Yoğun eşzamanlı düzenleme senaryosu yok; `sourceCodeSnapshot` + `unifiedDiff` aynı demo değerini çok daha sade verir.
- OpenTelemetry dağıtık izleme (`micrometer-tracing-bridge-otel`): Tek Spring Boot servisinde tracing collector kurmak aşırı mühendislik; `X-Request-Id` MDC ve Micrometer yeterli.
- RFC 9457 `ProblemDetail` göçü ve kullanıcı tanımlı regex koku motoru: Mevcut `RefactorLabErrorResponse` tüm testlerle uyumlu; kullanıcıdan regex almak ise ReDoS riski ve gereksiz karmaşıklık doğurur.
- Toplu (batch) analiz ucu ve harici LLM golden-set CI değerlendirmesi: Sunumda tekil snippet akışı yeterli; canlı API anahtarı gerektiren CI eval testleri kararsız ve kota tüketici olur.
