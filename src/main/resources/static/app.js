(function () {
    "use strict";

    var AUTH_STORAGE_KEY = "refactorlab.auth";
    var PAGE_SIZE = 10;

    var state = {
        auth: null,
        activeTab: "snippets",
        snippetsPage: 0,
        snippetsTotalPages: 0,
        selectedSnippetId: null,
        selectedSnippet: null,
        snippetHistory: [],
        lastResultView: null,
        reviewsPage: 0,
        reviewsTotalPages: 0,
        reviewStatusFilter: "PENDING"
    };

    var el = {};

    document.addEventListener("DOMContentLoaded", init);

    function init() {
        cacheElements();
        bindEvents();
        restoreSession();
    }

    function cacheElements() {
        el.loginView = document.getElementById("login-view");
        el.loginForm = document.getElementById("login-form");
        el.loginUsername = document.getElementById("login-username");
        el.loginPassword = document.getElementById("login-password");
        el.loginSubmitBtn = document.getElementById("login-submit-btn");
        el.loginError = document.getElementById("login-error");

        el.appView = document.getElementById("app-view");
        el.currentUser = document.getElementById("current-user");
        el.logoutBtn = document.getElementById("logout-btn");
        el.globalError = document.getElementById("global-error");
        el.globalErrorText = document.getElementById("global-error-text");
        el.globalErrorClose = document.getElementById("global-error-close");
        el.globalNotice = document.getElementById("global-notice");

        el.tabSnippets = document.getElementById("tab-snippets");
        el.tabReviews = document.getElementById("tab-reviews");
        el.tabStats = document.getElementById("tab-stats");
        el.panelSnippets = document.getElementById("panel-snippets");
        el.panelReviews = document.getElementById("panel-reviews");
        el.panelStats = document.getElementById("panel-stats");

        el.snippetFilterForm = document.getElementById("snippet-filter-form");
        el.filterLanguage = document.getElementById("filter-language");
        el.filterComplexity = document.getElementById("filter-complexity");
        el.filterResetBtn = document.getElementById("filter-reset-btn");
        el.toggleCreateBtn = document.getElementById("toggle-create-btn");
        el.createSnippetSection = document.getElementById("create-snippet-section");
        el.createSnippetForm = document.getElementById("create-snippet-form");
        el.createSnippetCancel = document.getElementById("create-snippet-cancel");
        el.createSnippetSubmit = document.getElementById("create-snippet-submit");
        el.snippetTitle = document.getElementById("snippet-title");
        el.snippetLanguage = document.getElementById("snippet-language");
        el.snippetComplexity = document.getElementById("snippet-complexity");
        el.snippetBottleneck = document.getElementById("snippet-bottleneck");
        el.snippetSource = document.getElementById("snippet-source");

        el.snippetList = document.getElementById("snippet-list");
        el.snippetsTotalBadge = document.getElementById("snippets-total-badge");
        el.snippetsPrev = document.getElementById("snippets-prev");
        el.snippetsNext = document.getElementById("snippets-next");
        el.snippetsPageInfo = document.getElementById("snippets-page-info");
        el.snippetDetail = document.getElementById("snippet-detail");

        el.reviewStatusFilter = document.getElementById("review-status-filter");
        el.refreshReviewsBtn = document.getElementById("refresh-reviews-btn");
        el.reviewList = document.getElementById("review-list");
        el.reviewsPrev = document.getElementById("reviews-prev");
        el.reviewsNext = document.getElementById("reviews-next");
        el.reviewsPageInfo = document.getElementById("reviews-page-info");

        el.refreshStatsBtn = document.getElementById("refresh-stats-btn");
        el.statsContent = document.getElementById("stats-content");
    }

    function bindEvents() {
        el.loginForm.addEventListener("submit", handleLoginSubmit);
        el.logoutBtn.addEventListener("click", handleLogout);
        el.globalErrorClose.addEventListener("click", clearBanners);

        el.tabSnippets.addEventListener("click", function () { switchTab("snippets"); });
        el.tabReviews.addEventListener("click", function () { switchTab("reviews"); });
        el.tabStats.addEventListener("click", function () { switchTab("stats"); });

        el.snippetFilterForm.addEventListener("submit", function (e) {
            e.preventDefault();
            state.snippetsPage = 0;
            loadSnippets();
        });
        el.filterResetBtn.addEventListener("click", function () {
            el.filterLanguage.value = "";
            el.filterComplexity.value = "";
            state.snippetsPage = 0;
            loadSnippets();
        });

        el.toggleCreateBtn.addEventListener("click", toggleCreateForm);
        el.createSnippetCancel.addEventListener("click", function () { setCreateFormOpen(false); });
        el.createSnippetForm.addEventListener("submit", handleCreateSnippet);

        el.snippetsPrev.addEventListener("click", function () {
            if (state.snippetsPage > 0) {
                state.snippetsPage -= 1;
                loadSnippets();
            }
        });
        el.snippetsNext.addEventListener("click", function () {
            if (state.snippetsPage + 1 < state.snippetsTotalPages) {
                state.snippetsPage += 1;
                loadSnippets();
            }
        });

        el.reviewStatusFilter.addEventListener("change", function () {
            state.reviewStatusFilter = el.reviewStatusFilter.value;
            state.reviewsPage = 0;
            loadReviews();
        });
        el.refreshReviewsBtn.addEventListener("click", loadReviews);
        el.reviewsPrev.addEventListener("click", function () {
            if (state.reviewsPage > 0) {
                state.reviewsPage -= 1;
                loadReviews();
            }
        });
        el.reviewsNext.addEventListener("click", function () {
            if (state.reviewsPage + 1 < state.reviewsTotalPages) {
                state.reviewsPage += 1;
                loadReviews();
            }
        });

        el.refreshStatsBtn.addEventListener("click", loadStats);
    }

    function restoreSession() {
        var raw = sessionStorage.getItem(AUTH_STORAGE_KEY);
        if (!raw) {
            showLoginView();
            return;
        }
        try {
            var parsed = JSON.parse(raw);
            if (parsed && typeof parsed.username === "string" && typeof parsed.password === "string" && parsed.username) {
                state.auth = parsed;
                showAppView();
                loadSnippets();
                return;
            }
        } catch (ignored) {
            // bozuk sessionStorage verisi temizlenir
        }
        clearStoredAuth();
        showLoginView();
    }

    function clearStoredAuth() {
        state.auth = null;
        sessionStorage.removeItem(AUTH_STORAGE_KEY);
    }

    function showLoginView() {
        el.appView.hidden = true;
        el.loginView.hidden = false;
        el.loginPassword.value = "";
        el.loginError.hidden = true;
        el.loginError.textContent = "";
    }

    function showAppView() {
        el.loginView.hidden = true;
        el.appView.hidden = false;
        el.currentUser.textContent = "Kullanıcı: " + state.auth.username;
        clearBanners();
    }

    function handleLoginSubmit(e) {
        e.preventDefault();
        var username = el.loginUsername.value.trim();
        var password = el.loginPassword.value;
        el.loginError.hidden = true;
        el.loginError.textContent = "";

        if (!username || !password) {
            showLoginError("Kullanıcı adı ve parola zorunludur.");
            return;
        }

        var candidateAuth = { username: username, password: password };
        el.loginSubmitBtn.disabled = true;
        el.loginSubmitBtn.textContent = "Doğrulanıyor...";

        apiFetch("/api/snippets?page=0&size=1", { authOverride: candidateAuth })
            .then(function () {
                state.auth = candidateAuth;
                sessionStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(candidateAuth));
                el.loginPassword.value = "";
                showAppView();
                switchTab("snippets");
            })
            .catch(function (err) {
                showLoginError(err.message || "Giriş başarısız oldu.");
            })
            .finally(function () {
                el.loginSubmitBtn.disabled = false;
                el.loginSubmitBtn.textContent = "Giriş Yap";
            });
    }

    function showLoginError(message) {
        el.loginError.textContent = message;
        el.loginError.hidden = false;
    }

    function handleLogout() {
        clearStoredAuth();
        state.selectedSnippetId = null;
        state.selectedSnippet = null;
        state.snippetHistory = [];
        state.lastResultView = null;
        showLoginView();
    }

    function encodeBasicAuth(auth) {
        var raw = auth.username + ":" + auth.password;
        var bytes = new TextEncoder().encode(raw);
        var bin = "";
        for (var i = 0; i < bytes.length; i++) {
            bin += String.fromCharCode(bytes[i]);
        }
        return "Basic " + btoa(bin);
    }

    function apiFetch(url, options) {
        var opts = options || {};
        var auth = opts.authOverride || state.auth;
        if (!auth) {
            return Promise.reject(new Error("Oturum bulunamadı. Lütfen tekrar giriş yapın."));
        }

        var headers = new Headers(opts.headers || {});
        headers.set("Authorization", encodeBasicAuth(auth));
        headers.set("X-Requested-With", "XMLHttpRequest");
        if (!headers.has("Accept")) {
            headers.set("Accept", "application/json");
        }
        if (opts.body && !headers.has("Content-Type")) {
            headers.set("Content-Type", "application/json");
        }

        return fetch(url, {
            method: opts.method || "GET",
            headers: headers,
            body: opts.body
        }).then(function (response) {
            if (!response.ok) {
                return parseApiError(response).then(function (err) {
                    if (response.status === 401 && !opts.authOverride) {
                        handleLogout();
                        showLoginError(err.message);
                    }
                    throw err;
                });
            }
            if (opts.rawResponse) {
                return response;
            }
            if (response.status === 204) {
                return null;
            }
            return response.json();
        });
    }

    function parseApiError(response) {
        return response.text().then(function (text) {
            var message = "İstek başarısız oldu (HTTP " + response.status + ").";
            if (text) {
                try {
                    var parsed = JSON.parse(text);
                    if (parsed && typeof parsed.message === "string" && parsed.message.trim()) {
                        message = "[" + (parsed.status || response.status) + "] " + parsed.message;
                    }
                } catch (ignored) {
                    // JSON değilse varsayılan durum mesajı kullanılır
                }
            }
            var error = new Error(message);
            error.status = response.status;
            return error;
        });
    }

    function showError(message) {
        el.globalNotice.hidden = true;
        el.globalErrorText.textContent = message;
        el.globalError.hidden = false;
    }

    function showNotice(message) {
        el.globalError.hidden = true;
        el.globalNotice.textContent = message;
        el.globalNotice.hidden = false;
    }

    function clearBanners() {
        el.globalError.hidden = true;
        el.globalErrorText.textContent = "";
        el.globalNotice.hidden = true;
        el.globalNotice.textContent = "";
    }

    function switchTab(tabName) {
        state.activeTab = tabName;
        clearBanners();

        var tabs = [
            { key: "snippets", btn: el.tabSnippets, panel: el.panelSnippets },
            { key: "reviews", btn: el.tabReviews, panel: el.panelReviews },
            { key: "stats", btn: el.tabStats, panel: el.panelStats }
        ];

        tabs.forEach(function (item) {
            var active = item.key === tabName;
            item.btn.setAttribute("aria-selected", active ? "true" : "false");
            item.panel.hidden = !active;
        });

        if (tabName === "snippets") {
            loadSnippets();
        } else if (tabName === "reviews") {
            loadReviews();
        } else if (tabName === "stats") {
            loadStats();
        }
    }

    function toggleCreateForm() {
        var isOpen = !el.createSnippetSection.hidden;
        setCreateFormOpen(!isOpen);
    }

    function setCreateFormOpen(open) {
        el.createSnippetSection.hidden = !open;
        el.toggleCreateBtn.setAttribute("aria-expanded", open ? "true" : "false");
        if (open) {
            el.snippetTitle.focus();
        }
    }

    function handleCreateSnippet(e) {
        e.preventDefault();
        clearBanners();

        var title = el.snippetTitle.value.trim();
        var language = el.snippetLanguage.value;
        var complexityLevel = el.snippetComplexity.value || null;
        var bottleneckType = el.snippetBottleneck.value.trim() || null;
        var sourceCode = el.snippetSource.value;

        if (!title || !sourceCode.trim()) {
            showError("Başlık ve kaynak kod alanları zorunludur.");
            return;
        }

        el.createSnippetSubmit.disabled = true;
        apiFetch("/api/snippets", {
            method: "POST",
            body: JSON.stringify({
                title: title,
                language: language,
                sourceCode: sourceCode,
                complexityLevel: complexityLevel,
                bottleneckType: bottleneckType
            })
        })
            .then(function (created) {
                el.createSnippetForm.reset();
                setCreateFormOpen(false);
                state.snippetsPage = 0;
                showNotice("Kod parçası oluşturuldu (#" + created.id + ").");
                loadSnippets();
                selectSnippet(created.id);
            })
            .catch(function (err) {
                showError(err.message);
            })
            .finally(function () {
                el.createSnippetSubmit.disabled = false;
            });
    }

    function loadSnippets() {
        var params = new URLSearchParams({
            page: String(state.snippetsPage),
            size: String(PAGE_SIZE),
            sort: "id",
            direction: "desc"
        });
        if (el.filterLanguage.value) {
            params.set("language", el.filterLanguage.value);
        }
        if (el.filterComplexity.value) {
            params.set("complexity", el.filterComplexity.value);
        }

        el.snippetList.textContent = "Yükleniyor...";
        apiFetch("/api/snippets?" + params.toString())
            .then(function (pageData) {
                renderSnippetList(pageData);
            })
            .catch(function (err) {
                el.snippetList.textContent = "";
                showError(err.message);
            });
    }

    function renderSnippetList(pageData) {
        el.snippetList.textContent = "";
        var items = pageData.content || [];
        var totalElements = pageData.totalElements || 0;
        var totalPages = pageData.totalPages || 0;
        state.snippetsTotalPages = totalPages;

        el.snippetsTotalBadge.textContent = totalElements + " kayıt";
        el.snippetsPageInfo.textContent = totalPages > 0
            ? "Sayfa " + (pageData.page + 1) + " / " + totalPages
            : "Sayfa 0 / 0";
        el.snippetsPrev.disabled = pageData.page <= 0;
        el.snippetsNext.disabled = pageData.page + 1 >= totalPages;

        if (items.length === 0) {
            var empty = document.createElement("p");
            empty.className = "empty-state";
            empty.textContent = "Filtrelere uygun kod parçası bulunamadı.";
            el.snippetList.appendChild(empty);
            return;
        }

        items.forEach(function (snippet) {
            var btn = document.createElement("button");
            btn.type = "button";
            btn.className = "snippet-item" + (snippet.id === state.selectedSnippetId ? " active" : "");
            btn.addEventListener("click", function () {
                selectSnippet(snippet.id);
            });

            var titleSpan = document.createElement("span");
            titleSpan.className = "snippet-item-title";
            titleSpan.textContent = "#" + snippet.id + " — " + snippet.title;
            btn.appendChild(titleSpan);

            var meta = document.createElement("div");
            meta.className = "meta-row";
            meta.appendChild(createBadge(snippet.language, "badge-lang"));
            if (snippet.complexityLevel) {
                meta.appendChild(createBadge(snippet.complexityLevel, "badge-" + snippet.complexityLevel.toLowerCase()));
            }
            if (snippet.ownerUsername) {
                var owner = document.createElement("span");
                owner.textContent = "@" + snippet.ownerUsername;
                meta.appendChild(owner);
            }
            btn.appendChild(meta);
            el.snippetList.appendChild(btn);
        });
    }

    function selectSnippet(snippetId) {
        state.selectedSnippetId = snippetId;
        state.lastResultView = null;

        // Aktif liste vurgusunu güncelle
        var buttons = el.snippetList.querySelectorAll(".snippet-item");
        buttons.forEach(function (btn) {
            btn.classList.toggle("active", btn.textContent.indexOf("#" + snippetId + " —") === 0);
        });

        el.snippetDetail.textContent = "Detaylar yükleniyor...";
        Promise.all([
            apiFetch("/api/snippets/" + snippetId),
            apiFetch("/api/snippets/" + snippetId + "/analyses")
        ])
            .then(function (results) {
                state.selectedSnippet = results[0];
                state.snippetHistory = results[1] || [];
                if (state.snippetHistory.length > 0) {
                    state.lastResultView = {
                        kind: "analysis",
                        data: state.snippetHistory[0]
                    };
                }
                renderSnippetDetail();
            })
            .catch(function (err) {
                el.snippetDetail.textContent = "";
                showError(err.message);
            });
    }

    function renderSnippetDetail() {
        var snippet = state.selectedSnippet;
        el.snippetDetail.textContent = "";
        if (!snippet) {
            return;
        }

        var header = document.createElement("div");
        header.className = "section-header";
        var titleWrap = document.createElement("div");
        var h2 = document.createElement("h2");
        h2.id = "detail-heading";
        h2.textContent = "#" + snippet.id + " — " + snippet.title;
        titleWrap.appendChild(h2);

        var meta = document.createElement("div");
        meta.className = "meta-row";
        meta.appendChild(createBadge(snippet.language, "badge-lang"));
        if (snippet.complexityLevel) {
            meta.appendChild(createBadge(snippet.complexityLevel, "badge-" + snippet.complexityLevel.toLowerCase()));
        }
        if (snippet.bottleneckType) {
            meta.appendChild(createBadge(snippet.bottleneckType, "badge-engine"));
        }
        if (snippet.ownerUsername) {
            var owner = document.createElement("span");
            owner.textContent = "Sahibi: " + snippet.ownerUsername;
            meta.appendChild(owner);
        }
        if (snippet.createdAt) {
            var dateSpan = document.createElement("span");
            dateSpan.textContent = formatDate(snippet.createdAt);
            meta.appendChild(dateSpan);
        }
        titleWrap.appendChild(meta);
        header.appendChild(titleWrap);
        el.snippetDetail.appendChild(header);

        var codeTitle = document.createElement("h3");
        codeTitle.textContent = "Kaynak Kod";
        el.snippetDetail.appendChild(codeTitle);
        el.snippetDetail.appendChild(createCodeBlock(snippet.sourceCode));

        var actions = document.createElement("div");
        actions.className = "detail-section action-row";

        var ruleBtn = document.createElement("button");
        ruleBtn.type = "button";
        ruleBtn.className = "btn btn-secondary";
        ruleBtn.textContent = "Kural Analizi";

        var aiBtn = document.createElement("button");
        aiBtn.type = "button";
        aiBtn.className = "btn btn-primary";
        aiBtn.textContent = "AI Modernizasyon";

        var persistLabel = document.createElement("label");
        persistLabel.className = "checkbox-label";
        var persistInput = document.createElement("input");
        persistInput.type = "checkbox";
        persistInput.id = "ai-persist-checkbox";
        persistInput.checked = true;
        var persistText = document.createElement("span");
        persistText.textContent = "Onay kuyruğuna kaydet";
        persistLabel.appendChild(persistInput);
        persistLabel.appendChild(persistText);

        ruleBtn.addEventListener("click", function () {
            runRuleAnalysis(snippet.id, ruleBtn);
        });
        aiBtn.addEventListener("click", function () {
            runAiModernization(snippet.id, persistInput.checked, aiBtn);
        });

        actions.appendChild(ruleBtn);
        actions.appendChild(aiBtn);
        actions.appendChild(persistLabel);
        el.snippetDetail.appendChild(actions);

        var outputContainer = document.createElement("div");
        outputContainer.id = "analysis-output";
        outputContainer.className = "detail-section";
        if (state.lastResultView) {
            renderResultCard(outputContainer, state.lastResultView);
        } else {
            var hint = document.createElement("p");
            hint.className = "muted-note";
            hint.textContent = "Henüz analiz sonucu yok. Kural Analizi veya AI Modernizasyon çalıştırabilirsiniz.";
            outputContainer.appendChild(hint);
        }
        el.snippetDetail.appendChild(outputContainer);

        var historySection = document.createElement("div");
        historySection.className = "detail-section";
        var historyHeading = document.createElement("h3");
        historyHeading.textContent = "Analiz Geçmişi (" + state.snippetHistory.length + ")";
        historySection.appendChild(historyHeading);

        if (state.snippetHistory.length === 0) {
            var noHistory = document.createElement("p");
            noHistory.className = "muted-note";
            noHistory.textContent = "Bu kod parçası için kayıtlı analiz geçmişi bulunmuyor.";
            historySection.appendChild(noHistory);
        } else {
            var historyList = document.createElement("div");
            historyList.className = "history-list";
            state.snippetHistory.forEach(function (item) {
                var row = document.createElement("div");
                row.className = "history-item";

                var left = document.createElement("div");
                left.className = "meta-row";
                var idStrong = document.createElement("strong");
                idStrong.textContent = "#" + item.id;
                left.appendChild(idStrong);
                left.appendChild(createBadge(item.engineName || "-", "badge-engine"));
                left.appendChild(createStatusBadge(item.reviewStatus));
                var smellsSummary = document.createElement("span");
                smellsSummary.textContent = item.detectedSmells || "-";
                left.appendChild(smellsSummary);

                var right = document.createElement("div");
                right.className = "action-row";
                var showBtn = document.createElement("button");
                showBtn.type = "button";
                showBtn.className = "btn btn-secondary btn-sm";
                showBtn.textContent = "Görüntüle";
                showBtn.addEventListener("click", function () {
                    state.lastResultView = { kind: "analysis", data: item };
                    renderSnippetDetail();
                });
                right.appendChild(showBtn);
                right.appendChild(createExportLink(item.id));

                row.appendChild(left);
                row.appendChild(right);
                historyList.appendChild(row);
            });
            historySection.appendChild(historyList);
        }
        el.snippetDetail.appendChild(historySection);
    }

    function runRuleAnalysis(snippetId, button) {
        clearBanners();
        button.disabled = true;
        button.textContent = "Analiz ediliyor...";

        apiFetch("/api/snippets/" + snippetId + "/analyses", { method: "POST" })
            .then(function (result) {
                state.lastResultView = { kind: "analysis", data: result };
                showNotice("Kural analizi tamamlandı (#" + result.id + ").");
                return apiFetch("/api/snippets/" + snippetId + "/analyses").then(function (history) {
                    state.snippetHistory = history || [];
                    renderSnippetDetail();
                });
            })
            .catch(function (err) {
                showError(err.message);
            })
            .finally(function () {
                button.disabled = false;
                button.textContent = "Kural Analizi";
            });
    }

    function runAiModernization(snippetId, persist, button) {
        clearBanners();
        button.disabled = true;
        button.textContent = "Modernize ediliyor...";

        apiFetch("/api/snippets/" + snippetId + "/ai-modernization?persist=" + (persist ? "true" : "false"), {
            method: "POST"
        })
            .then(function (result) {
                state.lastResultView = { kind: "ai", data: result };
                var modeLabel = result.aiUsed ? "Gemini AI" : "Kural tabanlı yedek";
                showNotice("Modernizasyon tamamlandı (" + modeLabel + ").");
                if (result.analysisId != null) {
                    return apiFetch("/api/snippets/" + snippetId + "/analyses").then(function (history) {
                        state.snippetHistory = history || [];
                        renderSnippetDetail();
                    });
                }
                renderSnippetDetail();
            })
            .catch(function (err) {
                showError(err.message);
            })
            .finally(function () {
                button.disabled = false;
                button.textContent = "AI Modernizasyon";
            });
    }

    function renderResultCard(container, view) {
        var isAi = view.kind === "ai";
        var d = view.data;
        var exportId = isAi ? d.analysisId : d.id;

        var header = document.createElement("div");
        header.className = "section-header";

        var left = document.createElement("div");
        var heading = document.createElement("h3");
        heading.textContent = isAi ? "AI Modernizasyon Sonucu" : "Kural Analizi Sonucu (#" + d.id + ")";
        left.appendChild(heading);

        var badges = document.createElement("div");
        badges.className = "meta-row";
        if (isAi) {
            badges.appendChild(createBadge(d.aiUsed ? "Gemini AI" : "Kural Tabanlı Fallback", d.aiUsed ? "badge-lang" : "badge-medium"));
            if (d.model) {
                badges.appendChild(createBadge("Model: " + d.model, "badge-engine"));
            }
            if (d.analysisId != null) {
                badges.appendChild(createBadge("Analiz #" + d.analysisId + " (PENDING)", "badge-status-PENDING"));
            }
        } else {
            if (d.engineName) {
                badges.appendChild(createBadge(d.engineName, "badge-engine"));
            }
            badges.appendChild(createStatusBadge(d.reviewStatus));
        }
        left.appendChild(badges);
        header.appendChild(left);

        if (exportId != null) {
            header.appendChild(createExportLink(exportId));
        }
        container.appendChild(header);

        // Kokular + Big-O
        var grid = document.createElement("div");
        grid.className = "detail-grid";

        var smellsBox = document.createElement("div");
        smellsBox.className = "info-box";
        var smellsLabel = document.createElement("div");
        smellsLabel.className = "info-box-label";
        smellsLabel.textContent = "Tespit Edilen Kod Kokuları";
        smellsBox.appendChild(smellsLabel);
        smellsBox.appendChild(renderSmellPills(d.detectedSmells));
        grid.appendChild(smellsBox);

        var bigOBox = document.createElement("div");
        bigOBox.className = "info-box";
        var bigOLabel = document.createElement("div");
        bigOLabel.className = "info-box-label";
        bigOLabel.textContent = "Big-O Karmaşıklık (Önce → Sonra)";
        bigOBox.appendChild(bigOLabel);
        var bigOVal = document.createElement("div");
        bigOVal.className = "bigo-box";
        var beforeSpan = document.createElement("span");
        beforeSpan.textContent = d.complexityBefore || "N/A";
        var arrowSpan = document.createElement("span");
        arrowSpan.className = "bigo-arrow";
        arrowSpan.textContent = "→";
        var afterSpan = document.createElement("span");
        afterSpan.textContent = d.complexityAfter || "N/A";
        bigOVal.appendChild(beforeSpan);
        bigOVal.appendChild(arrowSpan);
        bigOVal.appendChild(afterSpan);
        bigOBox.appendChild(bigOVal);
        grid.appendChild(bigOBox);

        container.appendChild(grid);

        // Teknikler / RAG bağlamı / Açıklama
        var techBox = document.createElement("div");
        techBox.className = "info-box detail-section";
        if (isAi) {
            var expLabel = document.createElement("div");
            expLabel.className = "info-box-label";
            expLabel.textContent = "Açıklama ve Uygulanan Teknikler";
            techBox.appendChild(expLabel);
            var expP = document.createElement("p");
            expP.textContent = d.explanation || "-";
            techBox.appendChild(expP);
            if (Array.isArray(d.retrievedContext) && d.retrievedContext.length > 0) {
                var ctxUl = document.createElement("ul");
                ctxUl.className = "context-list";
                d.retrievedContext.forEach(function (ctx) {
                    var li = document.createElement("li");
                    li.textContent = ctx;
                    ctxUl.appendChild(li);
                });
                techBox.appendChild(ctxUl);
            }
        } else {
            var techLabel = document.createElement("div");
            techLabel.className = "info-box-label";
            techLabel.textContent = "Önerilen Refactoring Teknikleri ve İpucu";
            techBox.appendChild(techLabel);
            var techP = document.createElement("p");
            techP.textContent = d.suggestedTechniques || "-";
            techBox.appendChild(techP);
            if (d.modernizationHint) {
                var hintP = document.createElement("p");
                hintP.className = "muted-note";
                hintP.textContent = d.modernizationHint;
                techBox.appendChild(hintP);
            }
        }
        container.appendChild(techBox);

        // Modernize Edilmiş Kod
        var modernizedText = isAi ? d.modernizedCode : d.modernizedExample;
        var modHeading = document.createElement("h4");
        modHeading.className = "detail-section";
        modHeading.textContent = "Modernize Edilmiş Kod";
        container.appendChild(modHeading);
        container.appendChild(createCodeBlock(modernizedText || "-"));

        // Unified Diff
        var diffHeading = document.createElement("h4");
        diffHeading.className = "detail-section";
        diffHeading.textContent = "Değişiklik Farkı (Unified Diff)";
        container.appendChild(diffHeading);
        container.appendChild(renderUnifiedDiff(d.unifiedDiff));
    }

    function renderSmellPills(smellsText) {
        var wrap = document.createElement("div");
        wrap.className = "smell-list";
        if (!smellsText || !smellsText.trim()) {
            var none = document.createElement("span");
            none.className = "smell-pill smell-pill-clean";
            none.textContent = "Belirtilmedi";
            wrap.appendChild(none);
            return wrap;
        }
        smellsText.split(",").forEach(function (part) {
            var token = part.trim();
            if (!token) {
                return;
            }
            var pill = document.createElement("span");
            var isClean = token.toLowerCase() === "no obvious smell";
            pill.className = isClean ? "smell-pill smell-pill-clean" : "smell-pill";
            pill.textContent = token;
            wrap.appendChild(pill);
        });
        return wrap;
    }

    function renderUnifiedDiff(diffText) {
        if (!diffText || !diffText.trim()) {
            var empty = document.createElement("p");
            empty.className = "muted-note";
            empty.textContent = "Kod farkı üretilmedi veya içerik aynı.";
            return empty;
        }
        var viewer = document.createElement("div");
        viewer.className = "diff-viewer";
        viewer.setAttribute("role", "region");
        viewer.setAttribute("aria-label", "Kod farkı görünümü");

        var lines = diffText.replace(/\r\n/g, "\n").split("\n");
        lines.forEach(function (line) {
            var row = document.createElement("div");
            var cls = "diff-ctx";
            if (line.indexOf("+++") === 0 || line.indexOf("---") === 0) {
                cls = "diff-meta";
            } else if (line.indexOf("@@") === 0) {
                cls = "diff-hunk";
            } else if (line.charAt(0) === "+") {
                cls = "diff-add";
            } else if (line.charAt(0) === "-") {
                cls = "diff-del";
            }
            row.className = "diff-line " + cls;
            row.textContent = line || " ";
            viewer.appendChild(row);
        });
        return viewer;
    }

    function createExportLink(analysisId) {
        var link = document.createElement("a");
        link.href = "/api/analyses/" + analysisId + "/export?format=markdown";
        link.className = "btn-export";
        link.textContent = "Rapor indir";
        link.addEventListener("click", function (e) {
            e.preventDefault();
            downloadReport(analysisId);
        });
        return link;
    }

    function downloadReport(analysisId) {
        clearBanners();
        apiFetch("/api/analyses/" + analysisId + "/export?format=markdown", {
            headers: { "Accept": "text/markdown, application/json" },
            rawResponse: true
        })
            .then(function (response) {
                return response.blob();
            })
            .then(function (blob) {
                var objectUrl = URL.createObjectURL(blob);
                var a = document.createElement("a");
                a.href = objectUrl;
                a.download = "analysis-" + analysisId + ".md";
                document.body.appendChild(a);
                a.click();
                document.body.removeChild(a);
                setTimeout(function () { URL.revokeObjectURL(objectUrl); }, 1000);
            })
            .catch(function (err) {
                showError(err.message);
            });
    }

    // ================= ONAY KUYRUĞU =================

    function loadReviews() {
        var params = new URLSearchParams({
            page: String(state.reviewsPage),
            size: String(PAGE_SIZE)
        });
        if (state.reviewStatusFilter) {
            params.set("status", state.reviewStatusFilter);
        }

        el.reviewList.textContent = "Yükleniyor...";
        apiFetch("/api/analyses?" + params.toString())
            .then(function (pageData) {
                renderReviewList(pageData);
            })
            .catch(function (err) {
                el.reviewList.textContent = "";
                showError(err.message);
            });
    }

    function renderReviewList(pageData) {
        el.reviewList.textContent = "";
        var items = pageData.content || [];
        var totalPages = pageData.totalPages || 0;
        state.reviewsTotalPages = totalPages;

        el.reviewsPageInfo.textContent = totalPages > 0
            ? "Sayfa " + (pageData.page + 1) + " / " + totalPages + " (" + pageData.totalElements + " kayıt)"
            : "Sayfa 0 / 0";
        el.reviewsPrev.disabled = pageData.page <= 0;
        el.reviewsNext.disabled = pageData.page + 1 >= totalPages;

        if (items.length === 0) {
            var emptyCard = document.createElement("div");
            emptyCard.className = "card empty-state";
            emptyCard.textContent = "Seçilen durumda inceleme kaydı bulunamadı.";
            el.reviewList.appendChild(emptyCard);
            return;
        }

        items.forEach(function (item) {
            var card = document.createElement("article");
            card.className = "card review-card";

            var header = document.createElement("div");
            header.className = "section-header";

            var left = document.createElement("div");
            var title = document.createElement("h3");
            title.textContent = "Analiz #" + item.id + " (Kod Parçası #" + item.snippetId + ")";
            left.appendChild(title);

            var meta = document.createElement("div");
            meta.className = "meta-row";
            if (item.engineName) {
                meta.appendChild(createBadge(item.engineName, "badge-engine"));
            }
            meta.appendChild(createStatusBadge(item.reviewStatus));
            if (item.createdAt) {
                var dateEl = document.createElement("span");
                dateEl.textContent = formatDate(item.createdAt);
                meta.appendChild(dateEl);
            }
            if (item.reviewedBy) {
                var revEl = document.createElement("span");
                revEl.textContent = "İnceleyen: " + item.reviewedBy;
                meta.appendChild(revEl);
            }
            left.appendChild(meta);
            header.appendChild(left);
            header.appendChild(createExportLink(item.id));
            card.appendChild(header);

            var grid = document.createElement("div");
            grid.className = "detail-grid";

            var smellBox = document.createElement("div");
            smellBox.className = "info-box";
            var smellLbl = document.createElement("div");
            smellLbl.className = "info-box-label";
            smellLbl.textContent = "Kod Kokuları";
            smellBox.appendChild(smellLbl);
            smellBox.appendChild(renderSmellPills(item.detectedSmells));
            grid.appendChild(smellBox);

            var bigOBox = document.createElement("div");
            bigOBox.className = "info-box";
            var bigOLbl = document.createElement("div");
            bigOLbl.className = "info-box-label";
            bigOLbl.textContent = "Big-O (Önce → Sonra) & Teknik";
            bigOBox.appendChild(bigOLbl);
            var bigOP = document.createElement("p");
            bigOP.className = "bigo-box";
            bigOP.textContent = (item.complexityBefore || "N/A") + " → " + (item.complexityAfter || "N/A");
            bigOBox.appendChild(bigOP);
            var techP = document.createElement("p");
            techP.className = "muted-note";
            techP.textContent = item.suggestedTechniques || "-";
            bigOBox.appendChild(techP);
            grid.appendChild(bigOBox);
            card.appendChild(grid);

            if (item.modernizationHint) {
                var hintP = document.createElement("p");
                hintP.textContent = item.modernizationHint;
                card.appendChild(hintP);
            }

            if (item.unifiedDiff && item.unifiedDiff.trim()) {
                card.appendChild(renderUnifiedDiff(item.unifiedDiff));
            } else if (item.modernizedExample) {
                card.appendChild(createCodeBlock(item.modernizedExample));
            }

            if (item.reviewStatus === "PENDING") {
                var decisionBox = document.createElement("div");
                decisionBox.className = "review-decision-box";

                var commentId = "review-comment-" + item.id;
                var commentLabel = document.createElement("label");
                commentLabel.setAttribute("for", commentId);
                commentLabel.textContent = "İnceleme Yorumu (opsiyonel, en fazla 500 karakter)";

                var commentInput = document.createElement("input");
                commentInput.type = "text";
                commentInput.id = commentId;
                commentInput.maxLength = 500;
                commentInput.placeholder = "Onay veya ret gerekçesi yazın...";

                var btnRow = document.createElement("div");
                btnRow.className = "action-row";

                var approveBtn = document.createElement("button");
                approveBtn.type = "button";
                approveBtn.className = "btn btn-approve btn-sm";
                approveBtn.textContent = "Onayla";

                var rejectBtn = document.createElement("button");
                rejectBtn.type = "button";
                rejectBtn.className = "btn btn-reject btn-sm";
                rejectBtn.textContent = "Reddet";

                approveBtn.addEventListener("click", function () {
                    submitReview(item.id, "APPROVED", commentInput.value, [approveBtn, rejectBtn]);
                });
                rejectBtn.addEventListener("click", function () {
                    submitReview(item.id, "REJECTED", commentInput.value, [approveBtn, rejectBtn]);
                });

                btnRow.appendChild(approveBtn);
                btnRow.appendChild(rejectBtn);
                decisionBox.appendChild(commentLabel);
                decisionBox.appendChild(commentInput);
                decisionBox.appendChild(btnRow);
                card.appendChild(decisionBox);
            } else if (item.reviewComment) {
                var noteP = document.createElement("p");
                noteP.className = "muted-note";
                noteP.textContent = "İnceleme Notu: " + item.reviewComment;
                card.appendChild(noteP);
            }

            el.reviewList.appendChild(card);
        });
    }

    function submitReview(analysisId, status, comment, buttons) {
        clearBanners();
        buttons.forEach(function (b) { b.disabled = true; });

        apiFetch("/api/analyses/" + analysisId + "/review", {
            method: "PATCH",
            body: JSON.stringify({
                status: status,
                comment: comment ? comment.trim() : null
            })
        })
            .then(function () {
                showNotice("Analiz #" + analysisId + " durumu " + status + " olarak güncellendi.");
                loadReviews();
            })
            .catch(function (err) {
                showError(err.message);
                buttons.forEach(function (b) { b.disabled = false; });
            });
    }

    // ================= İSTATİSTİK =================

    function loadStats() {
        el.statsContent.textContent = "Yükleniyor...";
        apiFetch("/api/stats")
            .then(function (stats) {
                renderStats(stats);
            })
            .catch(function (err) {
                el.statsContent.textContent = "";
                showError(err.message);
            });
    }

    function renderStats(stats) {
        el.statsContent.textContent = "";

        var summaryGrid = document.createElement("div");
        summaryGrid.className = "stats-summary-grid";
        summaryGrid.appendChild(createKpiCard("Toplam Kod Parçası", stats.totalSnippets || 0));
        summaryGrid.appendChild(createKpiCard("Toplam Analiz", stats.totalAnalyses || 0));
        el.statsContent.appendChild(summaryGrid);

        var chartsGrid = document.createElement("div");
        chartsGrid.className = "charts-grid";

        chartsGrid.appendChild(createBarChartCard(
            "Dile Göre Kod Parçaları",
            mapToBarEntries(stats.snippetsByLanguage),
            "bar-fill-lang"
        ));
        chartsGrid.appendChild(createBarChartCard(
            "Karmaşıklık Seviyesine Göre",
            mapToBarEntries(stats.snippetsByComplexityLevel),
            "bar-fill-complexity"
        ));
        chartsGrid.appendChild(createBarChartCard(
            "İnceleme Durumuna Göre Analizler",
            mapToBarEntries(stats.analysesByReviewStatus),
            "bar-fill-status"
        ));
        chartsGrid.appendChild(createBarChartCard(
            "En Sık Tespit Edilen Kod Kokuları",
            (stats.topDetectedSmells || []).map(function (entry) {
                return { label: entry.smell, count: entry.count };
            }),
            "bar-fill-smell"
        ));

        el.statsContent.appendChild(chartsGrid);
    }

    function createKpiCard(label, value) {
        var card = document.createElement("div");
        card.className = "card stat-kpi";
        var lbl = document.createElement("span");
        lbl.className = "subtitle";
        lbl.textContent = label;
        var val = document.createElement("strong");
        val.className = "stat-kpi-value";
        val.textContent = String(value);
        card.appendChild(lbl);
        card.appendChild(val);
        return card;
    }

    function mapToBarEntries(obj) {
        if (!obj) {
            return [];
        }
        return Object.keys(obj).map(function (key) {
            return { label: key, count: Number(obj[key]) || 0 };
        });
    }

    function createBarChartCard(title, entries, fillClass) {
        var card = document.createElement("section");
        card.className = "card";
        var h3 = document.createElement("h3");
        h3.textContent = title;
        card.appendChild(h3);

        if (!entries || entries.length === 0) {
            var empty = document.createElement("p");
            empty.className = "empty-state";
            empty.textContent = "Veri bulunmuyor.";
            card.appendChild(empty);
            return card;
        }

        var maxCount = entries.reduce(function (acc, item) {
            return Math.max(acc, item.count);
        }, 0);

        var chart = document.createElement("div");
        chart.className = "bar-chart";

        entries.forEach(function (item) {
            var row = document.createElement("div");
            row.className = "bar-row";

            var lbl = document.createElement("span");
            lbl.className = "bar-label";
            lbl.title = item.label;
            lbl.textContent = item.label;

            var track = document.createElement("div");
            track.className = "bar-track";
            var fill = document.createElement("div");
            fill.className = "bar-fill " + fillClass;
            var pct = maxCount > 0 ? Math.round((item.count / maxCount) * 100) : 0;
            fill.style.width = item.count > 0 ? Math.max(pct, 4) + "%" : "0%";
            if (item.count === 0) {
                fill.style.minWidth = "0";
            }
            track.appendChild(fill);

            var val = document.createElement("span");
            val.className = "bar-value";
            val.textContent = String(item.count);

            row.appendChild(lbl);
            row.appendChild(track);
            row.appendChild(val);
            chart.appendChild(row);
        });

        card.appendChild(chart);
        return card;
    }

    // ================= YARDIMCI DOM =================

    function createBadge(text, extraClass) {
        var span = document.createElement("span");
        span.className = "badge " + extraClass;
        span.textContent = text;
        return span;
    }

    function createStatusBadge(status) {
        var safeStatus = status || "PENDING";
        return createBadge(safeStatus, "badge-status-" + safeStatus);
    }

    function createCodeBlock(code) {
        var pre = document.createElement("pre");
        pre.className = "code-block";
        var codeEl = document.createElement("code");
        codeEl.textContent = code || "";
        pre.appendChild(codeEl);
        return pre;
    }

    function formatDate(isoString) {
        try {
            var date = new Date(isoString);
            if (isNaN(date.getTime())) {
                return isoString;
            }
            return date.toLocaleString("tr-TR");
        } catch (ignored) {
            return isoString;
        }
    }
})();
