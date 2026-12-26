# AGENTS.md — TaskCart (`HomeApp`)

Guia de contexto, arquitetura e sincronização para agentes trabalhando no repositório **HomeApp**.

---

## 1. Visão Geral do Projeto
- **Nome do App**: **TaskCart** (`com.homecore.taskcart`)
- **Plataforma**: Android Nativo (Kotlin, Jetpack Compose, Material Design 3 + Tema Hearth)
- **SDK / Build**:
  - `compileSdk = 36`, `targetSdk = 36`, `minSdk = 35` (alvo Galaxy S26 / Android 15+)
  - Gradle `8.14.3` + AGP `8.13.1` + Kotlin `2.0.21` + Compose BOM `2024.10.01`
  - Módulos Gradle: `:app` (TaskCart) e `:feature-media` (HomeCore Media — streaming)
  - Dependências principais: Navigation Compose, DataStore Preferences, WorkManager (`work-runtime-ktx`), AndroidX Browser (Custom Tabs PKCE SSO), OkHttp, Kotlinx Serialization, Coil Compose, Jetpack Glance (`1.1.1`), `dev.jdtech.mpv:libmpv:0.5.1` (`arm64-v8a`).
- **Arquitetura**: MVVM (`TaskCartViewModel` + `TaskCartUiState`), camada `TaskCartRepository` (`NetworkTaskCartRepository`), cliente HTTP `TaskCartApiClient`, persistência local `SessionPreferences`, agendador `WorkManagerReminderScheduler` e localização em segundo plano (`SupermarketLocationWorker`).

---

## 2. Sincronização Obrigatória com o Google Stitch
- **Projeto Google Stitch**: [`TaskCart Smart To-Do & Shopping`](https://stitch.google.com/projects/16383061672882518073)
- **Project ID**: `16383061672882518073`
- **Regra Obrigatória**: Sempre que qualquer tela, fluxo de navegação, componente visual, tema ou campo de formulário for criado ou modificado no código Kotlin/Compose do `HomeApp`, o agente **DEVE** sincronizar as alterações no projeto Stitch `16383061672882518073` usando o servidor MCP `stitch` (`download_file` + `update_screen` com `htmlCodeBase64` e `updateMask: ["html_code"]` para telas `DESIGN_V2` `node_*`, ou `generate_screen_from_text` para novas telas).

### Mapa de Telas no Stitch (`16383061672882518073`)
| Tela no App | Screen ID no Stitch | Descrição |
|---|---|---|
| `TaskListScreen` | `node_2636226693267823880` | **Lista de Tarefas** (tela inicial) — Afazeres, filtro de urgência e lembretes agendados |
| `ShoppingListScreen` | `node_13207875534561804711` | **Lista de Compras** — Itens pendentes, filtro de urgência, alerta por mercado e lembretes |
| `ReimbursementListScreen` | `node_9712516075373538165` | **Lista de Reembolsos** — Comprovantes em processamento e pagos |
| `AddRecordScreen` (Compra) | `node_204940482824712413` | **Adicionar Item** — Compra com supermercado, urgência, data/hora e responsável |
| `EditItemScreen` (`EditItemBottomSheet`) | `node_204940482824713612` | **Editar Item** — Edição/exclusão de compra ou tarefa, urgência, data/hora e responsável |
| `AddRecordScreen` (Tarefa) | `node_6666887932139431309` | **Adicionar Tarefa** — Tarefa com data/hora, urgência e responsável |
| `AddRecordScreen` (Reembolso) | `node_8408877295473961183` | **Adicionar Reembolso** — Upload obrigatório de foto de comprovante e recebedor |
| `SettingsScreen` | `node_6790233061106609830` | **Ajustes** — Aparência/Tema (M3 & Hearth + cor), localização permanente, raio, notificações e servidor |

---

## 3. Backend (`HomeDashboard`) & Segurança
- **Repositório companheiro**: `c:\Users\ferna\Documents\HomeDashboard\backend\src\taskcart\` (`models.rs`, `repository.rs`, `handlers.rs`, `sso.rs`, `tests.rs`)
- **Servidor Público**: `https://kazooie.tplinkdns.com` (fallback LAN: `http://192.168.0.56:8090`).
- **Autenticação PKCE `S256` Browser SSO**:
  - `GET /api/taskcart/auth/start` redireciona para `taskcart://auth/callback` se a sessão web (`homecore_session`) já estiver logada.
  - `POST /api/taskcart/auth/exchange` troca o `code` único + `codeVerifier` por JWT de 30 dias.
  - Proteções no backend: CSRF `Origin`/`Sec-Fetch-Site`, rate limit por IP, validação por magic bytes nos recibos (JPEG/PNG/WebP), sandbox CSP no download de recibos.
- **Usuários Reais**: Sempre utilizar exclusivamente usuários reais da tabela `dashboard_users` no PostgreSQL (ex.: `Fernando`, `Cristhinne`). Nunca inserir ou simular usuários fictícios.
- **Polling Incremental**: Listagens usam `?since=<RFC3339>` e retornam HTTP `200` vazio quando não há alterações.
- **Backup Desabilitado**: `android:allowBackup="false"` deve permanecer ativo no `AndroidManifest.xml`.

---

## 4. Regras de UI, Temas, Lembretes e Localização
- **Temas Suportados (`ui/theme/`)**:
  - **Material Design 3** (incluindo cores dinâmicas Material You no Android 12+) e **Hearth** (superfícies cream quentes no modo claro / obsidian-umber no modo escuro, acentos Terracota/Sálvia/Mel/Violeta/Oceano/Coral, cantos arredondados amplos via `MaterialTheme.shapes` e tipografia Hearth).
  - Modo de brilho selecionável: **Sistema**, **Claro** e **Escuro** (sincronizado com `enableEdgeToEdge` e `SystemBarStyle`).
  - Componentes nunca devem fixar cores ou raios de borda literais quando houver tokens em `MaterialTheme.colorScheme`, `MaterialTheme.shapes` ou `TaskCartTheme.extraColors`.
- **Navegação Principal, FAB Expressivo e Gestos de Cartão**:
  - Navegação inferior (`TaskCartBottomBar`) sincronizada com deslize horizontal (`HorizontalPager`) nas 4 telas de topo: `Tarefas` (início), `Compras`, `Reembolsos` e `Ajustes` separado por divisor sutil; a barra oculta suavemente (`150 ms`) ao rolar para baixo e reaparece ao rolar para cima (estilo YouTube).
  - Menu FAB M3 Expressivo (`TaskCartExpressiveFabMenu`) nas 3 telas de lista (`Tarefas`, `Compras`, `Reembolsos`), abrindo os botões `Compras`, `Tarefas` e `Reembolso` sobre scrim translúcido para criação direta sem seletor intermediário de tipo.
  - Toque rápido em itens de **Compras** ou **Tarefas** risca/alterna a conclusão imediatamente; toque longo (segurar) em itens de **Compras**, **Tarefas** ou **Reembolsos** dispara feedback tátil bem leve (`HapticFeedbackConstants.CLOCK_TICK`) e abre o pop-up (`ModalBottomSheet`) de edição/detalhes.
- **WindowInsets / Barra Superior**:
  - O `Scaffold` raiz autenticado em `TaskCartApp.kt` DEVE usar `contentWindowInsets = WindowInsets(0, 0, 0, 0)` para evitar duplicação da altura da status bar.
  - Apenas `TaskCartTopBar.kt` aplica `.statusBarsPadding()` uma única vez; as 4 telas de topo com barra inferior usam `contentWindowInsets = WindowInsets(0, 0, 0, 0)` no `Scaffold` interno, enquanto telas sem barra inferior (`AddRecordScreen`, `EditItemScreen`) usam `WindowInsets.navigationBars`.
- **Date & Time Picker (Tarefas e Compras)**:
  - Tanto **Compras** quanto **Tarefas** possuem agendamento de lembrete com seleção padrão do Android (`DatePickerDialog` + `TimePickerDialog` 24h `HH:mm`), armazenado como ISO-8601 em `reminderAt` (`TIMESTAMPTZ` no Postgres) + rótulo `reminderTime` (`dd/MM/yyyy HH:mm`) e agendado via `WorkManager`.
- **Localização Permanente em Background**:
  - Declarar `ACCESS_BACKGROUND_LOCATION` no manifest.
  - Seguir o fluxo oficial em duas etapas do Android 11+: permissão em uso (`ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`) -> diálogo explicativo -> solicitação de `ACCESS_BACKGROUND_LOCATION` ("Permitir o tempo todo") ou abertura dos ajustes do app.
  - `SupermarketLocationWorker` verifica periodicamente supermercados no raio configurado via Overpass API e envia notificação local quando há compras marcadas com `alertAtSupermarket = true`.
- **Transições de Tela e Animações de UI (Máximo 150 ms)**:
  - **Regra Obrigatória**: Toda transição de tela no `NavHost` (`enterTransition`, `exitTransition`, `popEnterTransition`, `popExitTransition`) e animações de exibição/transição na UI (`AnimatedVisibility`, `AnimatedContent`, `Crossfade`, etc.) devem ter duração máxima de **150 ms** (`tween(150)` ou menor).
  - Nunca deixar o `NavHost` sem transições explícitas, pois o padrão do `navigation-compose` é 700 ms.
- **Capitalização da Primeira Letra em Campos de Texto**:
  - Todo campo de texto de conteúdo (`Título`, `Título da Tarefa`, `Nome do Item`, `Descrição`, `Observações`) deve usar `KeyboardCapitalization.Sentences` e aplicar `capitalizeFirstChar(...)` no `onValueChange`, garantindo a primeira letra maiúscula mesmo em teclados sem auto-capitalização ou entradas coladas (exceto campos técnicos como e-mail, senha e URL).

---

## 5. Ambiente Local de Build e Validação (Windows PowerShell)
> **Importante**: O `JAVA_HOME` padrão do sistema (JDK 25) é incompatível com o Gradle `8.14.3`. Defina sempre JDK 21 antes de rodar o `./gradlew`:

```powershell
$env:JAVA_HOME = "C:\Users\ferna\.jdks\ms-21.0.7"
$env:ANDROID_HOME = "C:\Users\ferna\AppData\Local\Android\Sdk"

./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew connectedDebugAndroidTest
```

---

## 6. Release Rápida & Auto-Updater (GitHub Releases)
- **Repositório Público**: `https://github.com/FernandoCamp/task-cart`
- **Fonte de Versão do App**: `https://github.com/FernandoCamp/task-cart/releases/latest/download/version.json`
- **Módulo Isolado**: `app/src/main/java/com/homecore/taskcart/update/` (`UpdateManager`, `UpdateCheckWorker`, `UpdateVerifier`, `UpdatePreferences`, `UpdateNotifier`, `UpdateModels`).
- **ABI / Tamanho**: `ndk { abiFilters += "arm64-v8a" }` ativo em `app/build.gradle.kts` (~38 MB).
- **Backup da Keystore**: armazenado exclusivamente em `fernando@192.168.0.56:~/taskcart-signing/` (`taskcart-release.jks` + `.env` com `chmod 600`) e nos 4 secrets do GitHub Actions (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). Nunca commitar keystores ou senhas.
- **Publicar Nova Versão (preferir os scripts locais — ~35s em cache quente vs ~4m no GitHub Actions):**
  - **No mini-pc (`~/task-cart`)**:
    ```bash
    ./scripts/release.sh --version 1.0.2
    # opcional: --code <int>, --dry-run, --skip-git-push
    ```
  - **No PC (`HomeApp`)**:
    ```powershell
    .\scripts\release.ps1 -VersionName 1.0.2
    # opcional: -VersionCode <int>, -DryRun, -SkipGitPush
    ```
- Ambos os scripts incrementam `versionCode`/`versionName` em `app/build.gradle.kts`, assinam com a keystore de `~/taskcart-signing/`, calculam o SHA-256, geram `version.json`, fazem commit/push em `master` e publicam a release via `gh release create`.
- O app instalado no celular verifica automaticamente em foreground ao abrir e via `WorkManager` a cada 6h, baixa para `cacheDir/updates/`, valida o SHA-256, solicita permissão de fontes desconhecidas se necessário e abre o instalador (sem loop na mesma sessão).
- **Regra Obrigatória — Sempre Publicar a Release**: ao concluir qualquer alteração de código no app (funcionalidade, correção ou ajuste visual) e após validar com `./gradlew testDebugUnitTest compileDebugKotlin`, o agente **DEVE** commitar as mudanças e publicar uma nova release automaticamente com `./scripts/release.sh --version <próxima versão>` (incrementando o patch, ex.: `1.0.5` → `1.0.6`), sem esperar o usuário pedir. Ao final, informar o link, o `versionCode` e o SHA-256 da release.
- **Fallback CI**: `.github/workflows/release.yml` também publica automaticamente ao dar push em tags `v*` ou via `workflow_dispatch`.
- **Atenção (`--skip-git-push`):** **NUNCA** rodar `gh release create vX.Y.Z` (via `--skip-git-push`) antes de fazer commit e push na `master`, pois a tag criada aponta para o commit antigo e o GitHub Actions sobrescreve o APK e o `version.json` da release com o `versionCode` antigo!
- **Versão em Ajustes:** `SettingsScreen.kt` exibe `Versão do app` (`v${BuildConfig.VERSION_NAME}` / `Build ${BuildConfig.VERSION_CODE}`).

---

## 7. Módulo `:feature-media` (HomeCore Media)
- **Isolamento de UI/Task:** `MediaActivity` usa `android:taskAffinity="com.homecore.taskcart.media"`, `launchMode="singleTask"`, `supportsPictureInPicture="true"`, exposta via `<activity-alias>` `com.homecore.taskcart.MediaLauncherAlias` (**HomeCore Media**) e App Widget Jetpack Glance (`MediaContinueWidgetReceiver`).
- **Auth compartilhada:** `TaskCartApplication` injeta `MediaRuntime.authProvider` lendo `SessionPreferences` (`taskcart_prefs`).
- **Player Nativo (`libmpv`):** usa **`dev.jdtech.mpv:libmpv:0.5.1`** (pure Java JNI, `minCompileSdk=1`, compatível com Kotlin `2.0.21` e `compileSdk 36`; a `1.1.0` exige Kotlin `2.2` + `compileSdk 37`!). Configurado com `vo=gpu-next`, `hwdec=mediacodec`, `gpu-context=android`, `ao=audiotrack,opensles`, `sub-delay` ao vivo e `SurfaceView` via `AndroidView`.
- **Contrato REST alinhado ao `HomeCore` (`MediaApiClient.kt`):**
  - `GET /api/media/continue`, `PUT /api/media/history`
  - `GET /api/media/search`, `GET /api/media/titles/{imdb_id}`
  - `GET /api/media/streams?imdb_id=...`, `POST /api/media/resolve` (aceita links `RD+` diretos em `stream.url`)
  - `GET /api/media/subtitles?imdb_id=...`, `GET/PATCH /api/media/config`
  - Guarda explícita contra respostas `text/html` (evita despejar `index.html` do SPA no popup em caso de rota inválida).


