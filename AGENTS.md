# AGENTS.md — TaskCart (`HomeApp`)

Guia de contexto, arquitetura e sincronização para agentes trabalhando no repositório **HomeApp**.

---

## 1. Visão Geral do Projeto
- **Nome do App**: **TaskCart** (`com.homecore.taskcart`)
- **Plataforma**: Android Nativo (Kotlin, Jetpack Compose, Material Design 3 + Tema Hearth)
- **SDK / Build**:
  - `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`
  - Gradle `8.14.3` + AGP `8.13.1` + Kotlin `2.0.21` + Compose BOM `2024.10.01`
  - Dependências principais: Navigation Compose, DataStore Preferences, WorkManager (`work-runtime-ktx`), AndroidX Browser (Custom Tabs PKCE SSO), OkHttp, Kotlinx Serialization, Coil Compose.
- **Arquitetura**: MVVM (`TaskCartViewModel` + `TaskCartUiState`), camada `TaskCartRepository` (`NetworkTaskCartRepository`), cliente HTTP `TaskCartApiClient`, persistência local `SessionPreferences`, agendador `WorkManagerReminderScheduler` e localização em segundo plano (`SupermarketLocationWorker`).

---

## 2. Sincronização Obrigatória com o Google Stitch
- **Projeto Google Stitch**: [`TaskCart Smart To-Do & Shopping`](https://stitch.google.com/projects/16383061672882518073)
- **Project ID**: `16383061672882518073`
- **Regra Obrigatória**: Sempre que qualquer tela, fluxo de navegação, componente visual, tema ou campo de formulário for criado ou modificado no código Kotlin/Compose do `HomeApp`, o agente **DEVE** sincronizar as alterações no projeto Stitch `16383061672882518073` usando o servidor MCP `stitch` (`download_file` + `update_screen` com `htmlCodeBase64` e `updateMask: ["html_code"]` para telas `DESIGN_V2` `node_*`, ou `generate_screen_from_text` para novas telas).

### Mapa de Telas no Stitch (`16383061672882518073`)
| Tela no App | Screen ID no Stitch | Descrição |
|---|---|---|
| `HomeScreen` | `node_5080941076856701979` | **Início** — Abas (`Todas`, `Supermercado`, `Tarefas`), chips de filtro e resumo |
| `ShoppingListScreen` | `node_13207875534561804711` | **Lista de Compras** — Itens pendentes, alerta por mercado e lembretes |
| `TaskListScreen` | `node_2636226693267823880` | **Lista de Tarefas** — Afazeres, filtro de urgência e lembretes agendados |
| `ReimbursementListScreen` | `node_9712516075373538165` | **Lista de Reembolsos** — Comprovantes em processamento e pagos |
| `AddRecordScreen` (Compra) | `node_204940482824712413` | **Adicionar Item** — Compra com supermercado, data/hora e responsável |
| `EditItemScreen` | `node_204940482824713612` | **Editar Item** — Edição/exclusão de compra ou tarefa, data/hora e responsável |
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
- **WindowInsets / Barra Superior**:
  - O `Scaffold` raiz autenticado em `TaskCartApp.kt` DEVE usar `contentWindowInsets = WindowInsets(0, 0, 0, 0)` para evitar duplicação da altura da status bar.
  - Apenas `TaskCartTopBar.kt` aplica `.statusBarsPadding()` uma única vez, e cada `Scaffold` interno usa `contentWindowInsets = WindowInsets.navigationBars`.
- **Date & Time Picker (Tarefas e Compras)**:
  - Tanto **Compras** quanto **Tarefas** possuem agendamento de lembrete com seleção padrão do Android (`DatePickerDialog` + `TimePickerDialog` 24h `HH:mm`), armazenado como ISO-8601 em `reminderAt` (`TIMESTAMPTZ` no Postgres) + rótulo `reminderTime` (`dd/MM/yyyy HH:mm`) e agendado via `WorkManager`.
- **Localização Permanente em Background**:
  - Declarar `ACCESS_BACKGROUND_LOCATION` no manifest.
  - Seguir o fluxo oficial em duas etapas do Android 11+: permissão em uso (`ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`) -> diálogo explicativo -> solicitação de `ACCESS_BACKGROUND_LOCATION` ("Permitir o tempo todo") ou abertura dos ajustes do app.
  - `SupermarketLocationWorker` verifica periodicamente supermercados no raio configurado via Overpass API e envia notificação local quando há compras marcadas com `alertAtSupermarket = true`.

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
