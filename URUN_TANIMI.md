# RefactorLab — Ürün Tanımı ve Bitti Tanımı (DoD)

Legacy kod parçaları ve SQL sorgularındaki kod kokularını tespit eden, Martin Fowler refactoring teknikleriyle eşleştiren ve isteğe bağlı Gemini AI desteğiyle modernizasyon önerileri sunan Spring Boot REST API ürünü.

## 1. Ünlü bir geliştiricinin bu üründe görmek istemeyeceği şeyler

1. **Kodu sessizce üzerine yazan yapay zekâ** — *Ürünümüzde nasıl önlüyoruz:* AI yalnızca öneri (`AiModernizationResponse`) üretir; `sourceCode` üzerine yazmaz ve değişiklikler `REVIEWER` onay kuyruğundan (`PENDING` → `APPROVED`/`REJECTED`) geçmeden kesinleşmez.
2. **Sınırsız ve kontrolsüz LLM maliyeti** — *Ürünümüzde nasıl önlüyoruz:* AI varsayılan olarak kapalıdır (`AI_CHAT_MODEL=none`), çağrılar kullanıcı tetiklemelidir; `max-code-length` sınırı, sahiplik kontrolü, LLM timeout/`max-output-tokens` ve SHA-256 TTL önbellek ile kota korunur.
3. **LLM sağlayıcı bağımlılığı (vendor lock-in)** — *Ürünümüzde nasıl önlüyoruz:* `AiModernizationService` arayüzü ve Spring AI `ChatClient` soyutlaması kullanılır; AI kapalıyken veya çağrı başarısız olduğunda `aiUsed=false` ile kural tabanlı (`RefactoringCatalog` + DB) öneriye otomatik düşülür.
4. **Repoda unutulmuş sırlar ve loglanan anahtarlar** — *Ürünümüzde nasıl önlüyoruz:* `GEMINI_API_KEY` ve prod veritabanı kimlik bilgileri yalnızca ortam değişkenlerinden okunur; hiçbir sır koda gömülmez veya loglara yazılmaz.
5. **Prod ortamında varsayılan parolalar ve sınırsız DB yetkisi** — *Ürünümüzde nasıl önlüyoruz:* Parolalar Argon2id ile saklanır; `YOL_HARITASI` Kritik kapsamında `DataInitializer` prod seed hesapları (`test123`) ve `GRANT ALL ON *.*` yetkisi kaldırılır.
6. **Açıklamasız, kara kutu skorlar** — *Ürünümüzde nasıl önlüyoruz:* Her analiz sonucu tespit edilen kokuları (`detectedSmells`), önerilen Martin Fowler tekniğini, Big-O tahminini ve `modernizedExample` (planlanan `unifiedDiff` ile) gerekçeli olarak döndürür.
7. **Yanlış pozitif gürültüsü (false-positive noise)** — *Ürünümüzde nasıl önlüyoruz:* Yorum/string içi kalıplar elenir, `supports(language)` yönlendirmesiyle motorlar yalnızca kendi dillerini tarar ve kurallar `REVIEWER` tarafından yönetilir.
8. **Prompt-injection ile manipüle edilen AI yanıtları** — *Ürünümüzde nasıl önlüyoruz:* `sourceCode` desen kontrolü, `<code>` veri sınırı kaçış koruması, sistem prompt'u talimat izolasyonu ve yapılandırılmış çıktı (`.entity(...)`) + çıkış doğrulaması uygulanır.
9. **Mevcut istemcileri kıran sessiz API değişiklikleri** — *Ürünümüzde nasıl önlüyoruz:* Uç noktalar kararlı DTO record'ları (`CodeSnippetResponse`, `AnalysisResultResponse`, `PageResponse`) ve OpenAPI sözleşmesiyle sunulur; geriye dönük uyumsuz değişiklik yapılmaz.
10. **Sınırsız, yavaş ve N+1 sorgulu liste uçları** — *Ürünümüzde nasıl önlüyoruz:* `GET /api/snippets` beyaz listeli sıralama ve `size` 1-100 sayfalamasıyla çalışır; `AnalysisResult` `LAZY` yükleme ile `/api/analyses` ve `/api/rules` sayfalaması `YOL_HARITASI` Kritik'te tamamlanır.
11. **Anlaşılmaz hata yanıtları ve stack trace sızıntısı** — *Ürünümüzde nasıl önlüyoruz:* Tüm 4xx/5xx yanıtları `RefactorLabRestExceptionHandler` ve `RefactorLabSecurityErrorHandler` üzerinden tek tip `RefactorLabErrorResponse` (`status`, `message`, `timeStamp`) ve Türkçe mesajla döner; iç sınıf adı veya stack trace gizlenir.
12. **Gizli telemetri ve izinsiz dış ağ çağrıları** — *Ürünümüzde nasıl önlüyoruz:* Uygulama hiçbir kullanım telemetrisi veya gizli outbound çağrı yapmaz; tek dış istek açıkça etkinleştirilen (`AI_CHAT_MODEL=google-genai`) Gemini çağrısıdır.
13. **Başkasının koduna erişim ve kendi analizini onaylama (IDOR / self-approval)** — *Ürünümüzde nasıl önlüyoruz:* `CodeSnippetServiceImpl.verifyOwnership` sahiplik denetimi yapar; analiz/AI uçlarına sahiplik kontrolü ve `review()` akışına self-approval + durum makinesi engeli eklenir.
14. **Gizli büyü, gereksiz ağır bağımlılıklar ve karanlık tasarım** — *Ürünümüzde nasıl önlüyoruz:* Spring Data/Lombok yerine açık `EntityManager` DAO + constructor injection kullanılır; tüm davranış ve sınırlar `application.properties` üzerinden yapılandırılabilir ve belgelenmiştir.

## 2. Son kullanıcı için Bitti Tanımı

- [ ] **SK-1 — 5 dakikada kurulum ve ilk çalışma:** `README.md` adımları veya `docker compose up --build` ile uygulama ilk örnek verilerle 5 dakikada ayağa kalkar.
- [ ] **SK-2 — Açık ve anlaşılır arayüz:** Swagger UI, Postman koleksiyonu ve hafif tek sayfa Web Arayüzü (`static/index.html`) ile kod yapıştırma, analiz ve inceleme kuyruğu kolayca kullanılır.
- [ ] **SK-3 — Açıklanabilir analiz sonuçları:** Her sonuç koku listesi, refactoring tekniği, Big-O tahmini, modernize örnek ve önce/sonra `unifiedDiff` ile gerekçelendirilir.
- [ ] **SK-4 — Hızlı ve öngörülebilir yanıtlar:** Sayfalı listeler, dil/karmaşıklık/bottleneck filtreleri, `LAZY` ilişkiler ve AI TTL önbelleği ile gecikme düşük tutulur.
- [ ] **SK-5 — Güvenli ve isteğe bağlı AI:** Varsayılan kapalı AI, prompt-injection koruması, timeout/token sınırı, kural tabanlı otomatik fallback (`aiUsed=false`) ve `REVIEWER` onayı bulunur.
- [ ] **SK-6 — Anlaşılır Türkçe hata mesajları:** Tüm 400/401/403/404/409 hataları tek tip `RefactorLabErrorResponse` formatında ve anlaşılır Türkçe mesajlarla döner.
- [ ] **SK-7 — Rapor dışa aktarımı ve özet görünüm:** Analiz raporu Markdown olarak indirilebilir (`export?format=markdown`) ve teknik borç özeti (`GET /api/stats`) görüntülenebilir.
- [ ] **SK-8 — Çoklu dil doğruluğu ve düşük yanlış pozitif:** Java, SQL, JPQL, Kotlin, C# ve Python parçaları doğru motora yönlendirilir; yorum/string içi yanlış pozitifler filtrelenir.

## 3. Satın alan şirket için Bitti Tanımı

- [ ] **SKT-1 — Prod güvenliği ve sır yönetimi:** Argon2id parolalar, ortam değişkeniyle sır yönetimi, prod'da seed hesaplarının ve Swagger/Actuator iç uçlarının kapatılması, en az ayrıcalıklı DB kullanıcısı.
- [ ] **SKT-2 — Rol tabanlı erişim ve denetim izi (RBAC & Audit):** `VIEWER`/`DEVELOPER`/`REVIEWER` yetki ayrımı, sahiplik kontrolü, self-approval engeli ve `reviewedBy`/`reviewedAt`/`reviewComment` kayıtları.
- [ ] **SKT-3 — Docker Compose ile tek komutla dağıtım:** Çok aşamalı `Dockerfile` ve `docker-compose.yml` ile MySQL 8.4 + uygulama, AI env aktarımı, readiness healthcheck ve JVM bellek sınırı ile çalışır.
- [ ] **SKT-4 — Yeşil CI hattı ve kapsamlı testler:** GitHub Actions üzerinde birim, `@WebMvcTest` güvenlik dilimi, Testcontainers MySQL entegrasyon testleri ve `docker build` her push/PR'da yeşil geçer.
- [ ] **SKT-5 — Sürümlü veritabanı göçleri (Migrations):** Flyway (`V1__init.sql`+) ile tekrarlanabilir şema yönetimi ve tüm ortamlarda `ddl-auto=validate` doğrulaması.
- [ ] **SKT-6 — Gözlemlenebilirlik (Observability):** `/actuator/health` (liveness/readiness), `/actuator/info` (`build-info`), prod'da ECS JSON log, `X-Request-Id` MDC korelasyonu ve Micrometer metrikleri.
- [ ] **SKT-7 — Eksiksiz dokümantasyon ve API sözleşmesi:** Güncel `README.md`, OpenAPI 3 (`/v3/api-docs`), Swagger UI, Postman koleksiyonu ve kararlı DTO sözleşmesi.
- [ ] **SKT-8 — Açık lisans ve bağımlılık uyumluluğu:** Repoda `LICENSE` dosyası ve üçüncü parti kütüphane lisanslarının açık beyanı.
- [ ] **SKT-9 — Destek ve işletim el kitabı (Runbook):** Prod kurulum, anahtar/parola rotasyonu, AI kesinti (fallback) yönetimi ve arıza giderme adımlarını içeren operasyonel runbook.
- [ ] **SKT-10 — Yedekleme ve geri yükleme (Backup/Restore):** MySQL `refactorlab` veritabanı için düzenli yedekleme stratejisi ve doğrulanmış geri yükleme prosedürü.

## 4. Bitti Tanımı Durum Tablosu

| Madde | Durum | Referans / Not |
|---|---|---|
| SK-1 — 5 dakikada kurulum | mevcut | `README.md` ve `docker-compose.yml` hazır; tek akışlı demo doğrulaması `YOL_HARITASI` Faz 3. |
| SK-2 — Açık arayüz | YOL_HARITASI maddesi | Swagger UI ve Postman mevcut; tek sayfa Web Arayüzü (`static/index.html`) Faz 2. |
| SK-3 — Açıklanabilir sonuçlar | YOL_HARITASI maddesi | Koku, teknik, Big-O ve `modernizedExample` mevcut; `sourceCodeSnapshot` + `unifiedDiff` Faz 2. |
| SK-4 — Hızlı yanıtlar | YOL_HARITASI maddesi | Snippet sayfalama/filtreler mevcut; `LAZY`/N+1 ve liste sayfalama (Kritik), TTL cache (Faz 1). |
| SK-5 — Güvenli AI | YOL_HARITASI maddesi | Opt-in Gemini, fallback ve onay akışı mevcut; `<code>` kaçışı, timeout/token (Kritik), AI persist (Faz 2). |
| SK-6 — Türkçe hata mesajları | YOL_HARITASI maddesi | `RefactorLabErrorResponse` mevcut; hata sızıntısı temizliği ve `409`/`204`/`Location` Faz 1. |
| SK-7 — Rapor dışa aktarımı | YOL_HARITASI maddesi | Markdown export ve `GET /api/stats` özeti Faz 2. |
| SK-8 — Çoklu dil doğruluğu | YOL_HARITASI maddesi | Java/SQL motorları mevcut; yorum/string temizliği ve `supports(language)` yönlendirmesi Faz 1. |
| SKT-1 — Prod güvenliği | YOL_HARITASI maddesi | Argon2id ve HTTP Basic mevcut; prod seed/DB yetkisi ve Swagger/Actuator kilidi Kritik. |
| SKT-2 — RBAC & Audit | YOL_HARITASI maddesi | Roller, snippet sahipliği ve inceleme alanları mevcut; analiz/AI IDOR (Kritik), self-approval (Faz 1). |
| SKT-3 — Docker Compose | YOL_HARITASI maddesi | `Dockerfile` ve `docker-compose.yml` mevcut; AI env aktarımı (Kritik), healthcheck/JVM sınırı (Faz 3). |
| SKT-4 — Yeşil CI ve testler | YOL_HARITASI maddesi | Birim + `@WebMvcTest` temeli mevcut; test boşlukları (Faz 1), GitHub Actions CI + Testcontainers (Faz 3). |
| SKT-5 — Veritabanı göçleri | YOL_HARITASI maddesi | `sql/` scriptleri mevcut; Flyway (`V1__init.sql`) ve `ddl-auto=validate` geçişi Faz 3. |
| SKT-6 — Gözlemlenebilirlik | YOL_HARITASI maddesi | `/actuator/health` ve `/info` mevcut; probe, ECS JSON log, `X-Request-Id`, Micrometer, `build-info` Faz 3. |
| SKT-7 — Dokümantasyon & API | mevcut | `README.md`, OpenAPI 3, Swagger UI, Postman ve DTO'lar hazır (`RefactoringRule` DTO uyumu Faz 1). |
| SKT-8 — Lisans uyumluluğu | eksik | Repoda `LICENSE` dosyası ve üçüncü parti lisans özeti bulunmuyor. |
| SKT-9 — Destek & Runbook | eksik | Operasyonel runbook, anahtar rotasyonu ve arıza giderme belgesi bulunmuyor. |
| SKT-10 — Yedekleme & Geri yükleme | eksik | MySQL yedekleme/geri yükleme prosedürü ve doğrulama adımları tanımlı değil. |
