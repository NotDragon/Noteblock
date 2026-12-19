# NoteBlock Architecture Report

**Prepared:** 14 December 2026  
**Purpose:** Architecture proposal for a solo-developed personal educational notebook app  
**Scope:** Repository evaluation and implementation blueprint; no application code changes

## 1. Executive summary

Use **Xnotes for Android (`shardulvs/xnotes-android`) as the primary fork**, subject to a short device and code audit before committing to the fork. It is an Android/Kotlin/Jetpack Compose project with MIT licensing, extensive stylus and PDF features, editable content and a user-controlled file workflow. Those qualities align better with the Galaxy Tab S7 and ink-first priorities than a cross-platform abstraction or a small research project. Preserve its editor and ink engine. Add an application-owned document extension layer and durable local metadata around the existing native document format; do not rewrite the canvas or combine whole repositories.

Use **Adv Notes** as an implementation reference for provider adapters, calculator integration patterns and AI tool UI, not as the starting codebase. Reuse an individual library only after checking its source and transitive licences. Use **Saber** as a reference for cross-platform document portability and encrypted synchronization concepts. **Inklus** is an interesting fast-moving Flutter project, but its small repository footprint and GPL-3.0 licence make it a weaker starting point for this MIT Android fork. Repository descriptions and release notes are evidence of stated functionality, not a substitute for profiling the Galaxy Tab S7 or auditing the code paths.

The system should be local-first and modular within one Android app at first: an ink editor, document repository, typed-object renderers, AI and math services, and import/export. Keep every element in document coordinates and persist it as an editable object. Use local database metadata plus native document files and attachments; commit document transactions atomically and retain recovery snapshots. AI requests are explicit and return validated proposals. The user approves insertions, which become one undoable command. LaTeX renders locally, calculations run through a deterministic engine, and a Windows reader comes later from a read-only export/manifest contract.

This is a substantial one-person product. An initial useful foundation with AI bubbles, dependable saving, calculation and LaTeX is roughly **8–14 developer-months** after the fork audit; all PDF deliverables should be treated as a longer staged program (roughly **18–30 developer-months** to approach broad coverage). At one developer, calendar time will be longer. Keep sync, DOCX conversion, rich diagram generation and Office integration out of the first release.

### Status vocabulary

- **Verified (repository evidence):** the repository README, source tree, release notes, or licence text explicitly documents it. This report has not built or profiled the candidate apps.
- **Modify:** existing candidate functionality must be adapted to NoteBlock’s data model or workflow.
- **New:** implement in NoteBlock.
- **Integration:** use a separately maintained library or service behind an interface.
- **Unverified:** README or metadata claim that still needs code/device validation.
- **Optional:** defer unless personal use demonstrates value.

“Verified” below means verified in published repository evidence as of the preparation date, not independently quality-certified.

## 2. Candidate evaluation and selection

### Evidence and limitations

The workspace provided `NoteBlockRequirements.pdf` but no candidate source trees. Review used the public repository pages, READMEs, release pages and licence metadata linked below. No APK was installed, no code was compiled, and no Samsung Tab S7 measurements were available. Repository activity counts and release details are time-sensitive; recheck the selected branch, latest release, license and dependency tree before forking.

| Candidate | Verified evidence and strengths | Gaps / risks for NoteBlock | Licence and fit |
|---|---|---|---|
| **Xnotes** | README describes pressure-sensitive low-latency ink, S Pen support, editable strokes, infinite canvas and pages, lasso, PDF annotation/export, templates, tables and LaTeX in typed notes, split view and file-backed notes. README advertises Kotlin, Compose, Material 3; GitHub reports MIT. Release history records frequent fixes and feature releases; F-Droid lists Android 8+. | No AI exercise lifecycle, persistent page-anchored AI annotations, handwriting math-to-LaTeX, symbolic math API, academic hierarchy, floating original notebook windows, sync, DOCX import or a general typed object/document API is evidenced by the reviewed README. Claims of low latency and editability require Tab S7 profiling. Determine `.xnote` schema and extension points from source before designing migrations. | **MIT. Best primary fit** for Android-first ink and modest reuse constraints. Audit all dependencies, assets, fonts and formats separately. [Repository](https://github.com/shardulvs/xnotes-android), [README](https://github.com/shardulvs/xnotes-android/blob/master/README.md), [releases](https://github.com/shardulvs/xnotes-android/releases). |
| **Adv Notes** | README documents Android/Kotlin app, pressure-sensitive stylus, palm rejection, lasso, editable ink/text, PDF/image/Xournal++ and Samsung `.sdocx` import, Google Drive sync, AI solver/chat, provider choices, encrypted key storage, on-device `llama.cpp`, ML Kit digital ink and a C++ scientific calculator. MIT; code layout includes ink/editor/AI/sync/importer/data and tests. | Public repository page showed 93 commits and 3 stars at review versus Xnotes’ larger history; this is only a rough maturity signal. README describes JSON notebook storage and a bespoke single-app architecture. Tests are described but were not run. Provider breadth (including unofficial subscription sign-ins) increases maintenance and policy risk. Must review permission, persistence, threading and release signing details. | **MIT; useful reference/components only.** It is the closest functional demo, but not the strongest long-term editor foundation by available evidence. [Repository](https://github.com/moondotgz/adv-notes), [README](https://github.com/moondotgz/adv-notes#readme). |
| **Saber** | Flutter app with Android, Windows, macOS, Linux and iOS targets; repository reports thousands of stars/commits. README/repository describe handwriting, organization and cross-platform sync. GPL-3.0. Privacy policy states notes are encrypted for cloud sync and discloses metadata and Sentry behavior. | Cross-platform reach comes with Flutter/Dart, while NoteBlock’s target is Android S Pen quality and Xnotes is already native. GPL-3.0 imposes stronger distribution obligations if incorporated as a combined/derivative app; avoid importing its application code. Sync behavior and target-platform pen performance need direct evaluation. Current support does not eliminate the cost of a bespoke Windows reader. | **GPL-3.0; study architectural ideas, no code reuse without deliberate license review.** [Repository](https://github.com/saber-notes/saber), [privacy policy](https://github.com/saber-notes/saber/blob/main/privacy_policy.md). |
| **Inklus** | Flutter/Dart; README details pressure-aware ink, palm rejection, lasso, PDF import/export, `.inklus` portable notebooks, atomic local saves, version history, encrypted backups, ML Kit recognition, graphing and a math sheet. Android and Linux described, GPL-3.0. | Repository page showed 42 commits and 19 stars at review, much smaller than Xnotes/Saber. Its README’s broad “study hub” claims (including documents/spreadsheets) need feature-by-feature source inspection; maturity and APIs are not established by feature lists. GPL-3.0 and Flutter remain tradeoffs. Word import and symbolic solver support are not independently validated here. | **GPL-3.0; useful competitor/architecture reference only.** [Repository](https://github.com/Pedroj-64/inklus), [README](https://github.com/Pedroj-64/inklus#readme). |

**Source quality and maintenance:** The repo sizes, commits, release cadence and presence of tests are weak proxies only. Xnotes and Saber show larger public histories; Adv Notes and Inklus state test coverage. No candidate has received a static analysis, dependency audit, issue triage audit or code-quality review in this task. Create a Phase 0 checklist: build clean checkout, inspect Gradle and dependency licenses, inspect storage transaction boundaries, profile long strokes and large PDFs on the actual Tab S7, rotate/suspend/reopen during active writing, and recover from forced process termination.

**Selection rationale:** Xnotes offers the most leverage on the hardest product requirement—the pen experience—while keeping the implementation in Android’s native environment and using a permissive top-level license. A single Android app plus a later web reader is more tractable for one developer than porting the whole editor to a cross-platform framework now. Adv Notes demonstrates that several requested additions are feasible but its features do not offset the fork’s smaller visible history. Reassess if the code audit finds an unmaintainable editor model or Tab S7 latency problems.

**Samsung Notes compatibility:** Xnotes evidence supports PDFs and its own file format. No reviewed evidence proves native `.sdocx` import/export compatibility. Treat that requirement as unverified. If Samsung Notes ingestion is needed, start with exported PDF; separately investigate the reverse-engineered `.sdocx` parser from Adv Notes and its upstream format notes. Do not promise round-trip compatibility.

## 3. Feature gap and implementation disposition

| Requirement | Candidate baseline | NoteBlock disposition |
|---|---|---|
| FR-01 Core note-taking | Xnotes documents pen/highlighter, pressure, stylus behavior, eraser/lasso, pages, templates, PDF, images/text, undo/redo and export. | **Preserve/verify** editor. **Modify** persistence and command hooks. **New** autosave recovery tests and NoteBlock metadata; only add missing interaction details after device testing. |
| FR-02 Region AI | Adv Notes documents lasso-to-AI; Xnotes has lasso but not the AI context contract. | **Modify** selection exporter to provide rendered crop + selected editable objects + context. **New** provider-neutral agent and explicit consent. |
| FR-03 Persistent AI bubbles | No reviewed candidate evidence for this lifecycle. | **New** persisted `AIAnnotation` anchored in page coordinates, status, response and conversation. |
| FR-04 AI insertion | Adv Notes describes writing answer beside work; structured object proposals/approval are not evidenced. | **New** schema-validated proposal, placement UI, atomic command and undo. |
| FR-05 Calculator | Adv Notes has a scientific calculator; Inklus describes exact math sheet; neither establishes full requested CAS coverage. | **Integrate** SymPy behind a small local service or Android-portable CAS after prototype; **new** capability/result taxonomy and insertion. |
| FR-06 Math handwriting | ML Kit digital ink in Adv Notes is general handwriting recognition, not proof of mathematical structure recognition. | **New/integrate** math recognition provider adapter, editable preview and correction loop. Initial cloud opt-in provider; later evaluate local models. |
| FR-07 LaTeX | Xnotes README states LaTeX in typed notes, not necessarily independently transformable native equation objects or source-preserving export. | **Modify** if its equation model supports source; otherwise **new** equation object/renderer. KaTeX is initial renderer candidate. |
| FR-08 Floating notebooks | Xnotes advertises split view/two notes side by side, not a movable compact floating window sharing an original document. | **Modify/new** multi-editor state with one repository/document identity and coordinated writes. Later than core. |
| FR-09 Hierarchy | Xnotes has folders/file explorer; Adv Notes has library. | **Modify** notebook browser to arbitrary parent hierarchy, metadata, tags, backlinks and breadcrumbs; do not force school/subject levels. |
| FR-10 PDF/DOCX | Xnotes PDF import/annotation/export is documented; DOCX not evidenced. | **Preserve/verify** PDF. **New integration** DOCX visual conversion on a trusted desktop/local conversion path; editable import deferred. |
| FR-11 Office | No baseline integration evidenced. | **Optional integration** through Microsoft Graph using user OAuth only after core is stable. |
| FR-12 Windows/sync | Xnotes is Android and local-file based; Saber is cross-platform with sync. | **New** read-only web client and synchronization only after stable serialization. Conflict copies at notebook granularity first. |
| FR-13 Graphs | Not evidenced for Xnotes. Adv Notes describes sketch-to-graph; Inklus describes graphs. | **New** editable function graph objects, expression/configuration retained; deterministic local renderer/math engine. |
| FR-14 Diagrams | Xnotes has shapes; general scientific diagram authoring is not evidenced. | **New, staged** editable vector primitives/templates; AI only proposes structured diagrams. Raster generation is not the scientific default. |
| FR-15 Tables | Xnotes README states typed tables, but not independent table objects or ink cells. | **Verify/modify** table editing and serialization; elevate table to document object only if existing representation is inadequate. Ink-in-cell optional. |

## 4. Architecture at a glance

Start as a modular Android application. Do not create a backend until synchronization or multi-device AI credential brokering has a concrete need. Keep interfaces explicit so the local editor is independent from providers.

```mermaid
flowchart LR
  UI[Compose screens and editor shell] --> ED[Editor controller and command history]
  ED --> INK[Xnotes ink canvas and input]
  ED --> DOC[Document repository]
  DOC --> FILE[Native notebook files and attachments]
  DOC --> DB[Room or SQLite metadata index]
  ED --> OBJ[Object renderer registry]
  OBJ --> CANVAS[Document-space page renderer]
  ED --> AI[AI use cases]
  AI --> PROV[Provider adapters]
  AI --> TOOL[Validated tool gateway]
  TOOL --> CAS[Local math engine]
  AI --> DOC
  ED --> REC[Recognition provider]
  DOC --> EXP[Import/export adapters]
  DOC --> SYNC[Later sync adapter]
  WEB[Later Windows reader] --> API[Read-only export/manifest API]
  DOC --> API
```

### Architecture decisions

| Decision | Problem and options | Recommendation and tradeoffs | Dependencies and future effect |
|---|---|---|---|
| Fork vs rewrite | A rewrite risks years spent replicating ink. | Fork Xnotes; preserve canvas and editor mechanics. Cost: upstream churn and need to understand its data model. | Pin an upstream commit; keep NoteBlock changes in coherent modules; maintain a rebasing policy. |
| Native Android vs Flutter | Cross-platform code shares UI; native offers a direct path to Android stylus APIs and existing Xnotes. | Keep Kotlin/Compose on Android. Windows read-only web client later, not full editor. Cost: two UI stacks eventually. | Stable document serialization is the boundary that makes this affordable. |
| Local file vs database-only | Database-only is easy to index but makes documents opaque; flat files support backup and exchange. | Native notebook file remains canonical for page content; SQLite/Room indexes hierarchy, search and state. Attach binary assets separately or inside a package with atomic replace. Cost: transactional coordination. | One `DocumentRepository` owns commits and index repair. Test interrupted writes. |
| Extending object model | Adding every feature to a stroke-specific editor couples everything. | Use a typed object registry and command interface, but keep the first implementation internal rather than a public plug-in SDK. | Object type versioning and renderer registration need to precede AI insertion and desktop reader. |
| CAS location | Pure Kotlin CAS has limited coverage; Python server adds ops; Python-on-device adds packaging. | Prototype SymPy in a bundled local Python/WASM runtime only if Android performance/size proves acceptable; alternatively select a maintained Android CAS. No network backend for core calculations. | Isolate behind `MathEngine`; bound execution time/memory and whitelist supported operations. |
| Sync timing | Early sync adds conflict and auth complexity. | Local-only first; later sync immutable revisions and attachments with manifest/checksum, retain conflict copies. | Stable schema, revision IDs and deletion tombstones required. |
| AI credential strategy | Embedding a shared secret in an APK is unsafe. | Bring-your-own-key, encrypted local credential storage; provider API calls only on explicit action. Do not operate shared-key server in personal project. | Provider adapter makes model/provider switch local to AI module. |

## 5. Recommended stack and repository shape

### Stack

- **Android UI/editor:** existing Xnotes Kotlin + Jetpack Compose implementation; keep the existing custom canvas and stylus input path. Android Ink API is a reference/possible component, not an automatic replacement: it supplies low-latency drawing primitives but migrating a mature renderer can damage input feel.
- **Storage:** existing `.xnote` document implementation as authoritative after schema inspection; Room/SQLite for library metadata, hierarchy, search index and sync bookkeeping. Atomic temp-file write + fsync + rename; journal/snapshot recovery for database and files.
- **Ink:** preserve stroke points, pressure, time and tool/style data; keep document-space coordinates. Persist pressure data even if a renderer normalizes display widths.
- **LaTeX:** KaTeX initially if its WebView/HTML rendering and export accessibility work offline; cache rendered output but preserve source as canonical. Native renderer is a later choice if WebView perf/selection proves poor. KaTeX MIT.
- **Math:** `MathEngine` provider contract. Prototype SymPy locally for broad secondary/early university coverage, with an explicit bounded supported subset; its BSD license is permissive. Do not use an AI model as the evaluator.
- **Recognition:** `RecognitionProvider`; try on-device Google ML Kit Digital Ink for ordinary text and a provider with mathematical layout output for math. ML Kit supports captured stroke input and downloadable language models, but generic handwriting results do not meet the math-LaTeX requirement.
- **AI:** provider-neutral Kotlin interface; adapters for one chosen multimodal provider first. SSE streaming where supported. All tool results and proposals JSON-schema validated. No shared credentials in client.
- **Graphs/diagrams:** retained semantic model; draw with canvas/SVG/vector objects. Math engine computes data; graph object stores expressions, ranges, axes and style.
- **DOCX:** visual conversion to PDF is the first mode. Evaluate LibreOffice conversion executed locally on Windows or an explicitly configured conversion service; a tablet-only offline LibreOffice dependency is too heavy for Phase 1. No service call without clear consent.
- **Windows:** static/read-only SvelteKit or plain web client consuming a versioned exported manifest and assets; initially local-folder or user-controlled static hosting. Do not let a web client write native notebook files before a conflict protocol exists.
- **Microsoft:** Graph optional. OAuth authorization code with PKCE and least permissions; Microsoft account is not needed for core app.

### Proposed NoteBlock packages

Keep the fork’s current source structure during the first stabilization period. After establishing a baseline, add modules along responsibilities rather than reorganizing all source at once:

```text
app/                         # existing Xnotes application and editor
  editor/                    # editor shell, tool routing, multi-editor state
  ink/                       # preserve upstream canvas/input implementation
  document/
    model/                   # typed objects, schema versions, migrations
    repository/              # atomic writes, snapshots, attachment store
    commands/                # undoable document mutations
    render/                  # object renderer registry
  library/                   # hierarchy, tags, search, bookmarks
  ai/
    api/                     # provider, request, response and tool contracts
    providers/               # one chosen provider initially
    annotations/             # persistent bubble, lifecycle and follow-ups
  math/                      # MathEngine API, parser, result types
  recognition/               # recognition provider boundary and preview
  importexport/              # PDF, image, DOCX-to-PDF, portable export
  sync/                      # later; manifest, revisions, conflict copies
  security/                  # credential vault, file validation, consent
desktop-reader/              # later read-only Windows web client
docs/                        # architecture, schemas, ADRs, licenses
```

## 6. Document model, schema and persistence

### Object model

The base object uses document-space coordinates and stable identity. Geometry is in points or a fixed logical unit; never store view pixels. Use immutable IDs (UUID), page ID, z-order, transform, timestamps and schema version. Store stroke samples as compact arrays/deltas with `x`, `y`, pressure, elapsed time and optional tilt; avoid JSON float expansion for large notebooks if the native format already has a compact representation.

```text
Document(id, schemaVersion, title, createdAt, modifiedAt, pageOrder[], metadata)
Page(id, width, height, background, template?, objectOrder[], sourcePdfPage?)
DocumentObject(id, pageId, type, version, transform, bounds, zIndex, style, createdAt, updatedAt)
  InkStroke(samples[], brush, pressureCurve, blendMode)
  InkGroup(strokeIds[])
  TextBox(text, richText?, alignment, font)
  LatexEquation(source, displayMode, renderHints)
  Image(assetId, crop, altText?)
  PDFPage(assetId, sourcePage, crop, rotation)
  Graph(expressions[], ranges, axes, grid, labels, style, computedDataCache?)
  Diagram(nodes[], edges[], layout, style)
  Table(rows[], columns[], cells[], style)
  Shape(geometry, label?)
  AIAnnotation(anchor, selectionSnapshot, promptKind, status, responseBlocks[], provider, model, timestamps)
  ObjectGroup(childIds[])
```

Objects reference assets by immutable content hash. AI response blocks use a safe constrained format (`paragraph`, `math`, `list`, `table`, `graph`, `diagram`) rather than arbitrary HTML. Preserve raw LaTeX and original imported PDF bytes. Mark provenance (`user`, `ai`, `imported`) separately from visual style.

### Database schema (library/index)

Content is canonical in the notebook document; the relational DB is a rebuildable index and operational ledger.

```sql
Notebook(id TEXT PRIMARY KEY, parent_id TEXT NULL, title TEXT NOT NULL,
         description TEXT, color TEXT, icon TEXT, cover_asset TEXT,
         sort_key REAL, pinned INTEGER, created_at INTEGER, modified_at INTEGER,
         file_uri TEXT NOT NULL, schema_version INTEGER, revision_id TEXT,
         deleted_at INTEGER, FOREIGN KEY(parent_id) REFERENCES Notebook(id));
Tag(id TEXT PRIMARY KEY, name TEXT UNIQUE);
NotebookTag(notebook_id TEXT, tag_id TEXT, PRIMARY KEY(notebook_id, tag_id));
Bookmark(id TEXT PRIMARY KEY, notebook_id TEXT, page_id TEXT, object_id TEXT,
         label TEXT, sort_key REAL);
Recent(notebook_id TEXT PRIMARY KEY, opened_at INTEGER);
SearchText(notebook_id TEXT, page_id TEXT, object_id TEXT, text TEXT,
           PRIMARY KEY(notebook_id, page_id, object_id)); -- FTS virtual table where available
Revision(id TEXT PRIMARY KEY, notebook_id TEXT, parent_revision TEXT,
         content_hash TEXT, created_at INTEGER, device_id TEXT, reason TEXT);
SyncState(notebook_id TEXT PRIMARY KEY, acknowledged_revision TEXT,
          remote_etag TEXT, last_synced_at INTEGER, conflict_state TEXT);
```

Use recursive queries for unlimited hierarchy depth. Validate that moves do not create cycles. For NoteBlock-specific page metadata not supported by the native format, store it in versioned sidecar manifest or migrate the notebook format only after compatibility tests.

### Serialization, saves and migration

1. Load a document through a repository that validates schema, assets and checksums.
2. Editor changes become commands; commands update in-memory document state and append a dirty revision.
3. Debounced background persistence writes a complete new generation to a temporary path, flushes it, then atomically replaces the previous generation. Retain at least one previous generation until the new generation is reopened/validated.
4. On launch, reconcile DB index with document manifest and rebuild stale search rows. Treat the DB index as disposable, documents as recoverable source of truth.
5. Add `schemaVersion` at document and object level. Migrations are ordered, idempotent and preserve unknown optional fields where feasible. Back up before destructive migration. Ship a downgrade/read-only path for unknown future versions.

Do not assume the Xnotes format is a JSON object model: inspect the actual source and native file format before implementing sidecars or migrations. Prefer extending its existing serialization over wrapping it in a second competing canonical format.

## 7. Editor, stylus and rendering

Keep the existing Xnotes input/render pipeline as a protected subsystem. Treat low latency, correct palm rejection and stable pressure as release blockers. Input events must be processed on the UI/input path; expensive hit testing, PDF rasterization, recognition, saves and AI run off the hot path. Use viewport transforms only at render time. Cache page tiles and PDF rasters; invalidate only affected regions; load pages and assets lazily.

Stylus pipeline: Android motion event → tool/input mode resolver (tool type, pressure, button, hover) → palm/finger policy → document-space sample conversion → live stroke renderer → finalized stroke command → persistence queue. Preserve raw points needed for recognition and transform operations. Test the actual Tab S7 across orientation, charging, screen refresh, full-page PDF, long sessions and memory pressure; the Android Ink API is documented as low-latency but is not proof the fork uses it.

```mermaid
sequenceDiagram
  participant Pen as S Pen
  participant Input as Ink input/canvas
  participant Cmd as Command history
  participant Repo as Document repository
  participant Store as File + metadata store
  Pen->>Input: Motion event with pressure/time
  Input->>Input: reject palm, map viewport to document units
  Input-->>Pen: draw live predicted/active stroke
  Input->>Cmd: finalize AddStroke command
  Cmd->>Repo: apply command and mark page dirty
  Repo-->>Input: committed render state
  Repo->>Store: async atomic checkpoint
```

Undo/redo is command based. AI insertion, lasso transforms, deletion and multi-object paste should each be one transaction and one undo item. Keep rendering state separate from persisted model state; selection handles and active stroke are transient.

## 8. AI region workflow, annotation lifecycle and interfaces

### Data flow and interaction

On an explicit Solve/Explain/Check/Hint action, freeze a selection snapshot, render a tight crop with scale and page coordinates, attach selected structured objects and opt-in nearby context, then send through the selected provider. Show a page-anchored progress bubble immediately and persist the request state. On completion, store provider/model, response blocks, source selection, timestamps and conversation ID. A retry or follow-up appends a turn to that annotation. Delete removes annotation and its response payload in the same undoable action; provider-side retention is governed by provider terms and user settings.

```mermaid
sequenceDiagram
  participant User
  participant Editor
  participant Annotation as AI annotation store
  participant Agent as AI coordinator
  participant Provider
  participant Validator
  User->>Editor: Lasso region, choose Explain
  Editor->>Editor: Freeze crop + selected objects + context
  Editor->>Annotation: Save status=queued/generating at page anchor
  Editor->>Agent: AIRequest with explicit consent and task
  Agent->>Provider: multimodal request
  Provider-->>Agent: streamed text / structured tool proposal
  Agent->>Validator: validate response blocks and operations
  Validator-->>Annotation: approved response or validation error
  Annotation-->>Editor: update bubble status
  User->>Editor: Insert answer, choose location
  Editor->>Validator: validate insertion again
  Validator-->>Editor: one atomic document command
```

### Provider and tool contracts

```kotlin
interface AiProvider {
  val id: String
  suspend fun generate(request: AiRequest, emit: suspend (AiEvent) -> Unit): AiResult
}
data class AiRequest(
  val task: TaskKind, val pageId: Id, val selection: SelectionSnapshot,
  val context: List<ContextItem>, val conversation: List<Turn>,
  val allowedTools: Set<ToolName>, val privacyMode: PrivacyMode
)
sealed interface AiEvent { data class Delta(val text: String); data class ToolCall(val proposal: ToolProposal) }
interface AiTool { val name: ToolName; suspend fun execute(input: JsonObject): ToolResult }
```

Allowed tools are narrow and typed: `getSelectedRegion`, `getPageContext`, `getDocumentMetadata`, `calculateExpression`, `findAvailableSpace`, and proposal-only `insertText`, `insertLatex`, `insertGraph`, `insertDiagram`, `insertTable`. The AI gateway must not expose arbitrary filesystem, network or document mutation calls. Every object proposal passes size, coordinate, expression, HTML/URL and schema validation. Insertions require user approval and run as a single command. Use capability-based allowlists per task; a “check my work” request need not have insertion capability.

### Bubble requirements

Store anchor in page/document coordinates with fallback position and association to selection IDs. Bubble is an overlay and excluded from normal selection. Zoom/scroll transform naturally with the page; moving bubble changes only its anchor. Status values: `queued`, `generating`, `complete`, `failed`, `cancelled`. Persist last error and retry action. The compact response panel supports math rendering, steps, tables, graphs and supported diagram blocks. Keep annotation data in the notebook document, with a durable snapshot of selected content so edits later do not silently change the original question.

### Security and privacy

No embedded shared provider secret. BYOK keys in Android Keystore-backed encrypted storage. Show what selection and context will be sent; make document transmission action-triggered. Redact logs, provide clear/delete controls, avoid telemetry by default. AI output is untrusted: validate operations, URLs, markup, resource sizes and math expressions. Pin TLS via standard platform policy, support provider deletion controls only where offered, and disclose that local deletion cannot force a provider to erase a submitted request.

## 9. Mathematics, recognition and LaTeX

### Calculator

Expose a deterministic `MathEngine.evaluate(Expression, assumptions, mode)` interface returning a tagged result: `Exact`, `Approximate`, `SolutionSet`, `StepResult`, `Unsupported`, `InvalidInput`, `TimedOut`, `EngineError`. Parse typed text or a supported LaTeX subset to a safe AST; never `eval` arbitrary Python. Let users switch exact/numeric forms where available. Prioritize arithmetic, fractions, powers/roots/logs, simplification, polynomial and linear systems, quadratics, common derivatives/integrals, limits, trigonometry, complex numbers, vectors/matrices. Unsupported capability must return a clean typed status.

SymPy is broad and BSD licensed but not a native Android library. A small isolated embedded runtime is a likely long-term route if it meets app size, startup and memory budgets; its use must be prototyped before adoption. Adv Notes documents a C++ calculator submodule but the README itself describes an fx-991CEX feature set, not the full requested CAS. Avoid relying on network-only Python for offline calculations.

### Handwriting recognition

Selection → identify stroke groups → spatial/temporal normalization → provider request → candidate LaTeX + confidence/alternatives → editable preview → user correction → insert/replace/send to CAS/graph. Preserve source strokes until user confirms replacement. Recognition providers implement `recognize(strokes, language, domain): candidates`; include provider, model version and recognition timestamp in metadata. ML Kit’s Android digital ink interface consumes stroke points and downloads language models, useful for prose; it does not by itself establish structured mathematical recognition. Evaluate a math-aware commercial provider only after comparing privacy, recurring costs, license/terms and correction quality on the developer’s actual handwriting. Offline fallback can remain manual LaTeX entry.

### LaTeX objects

`LatexEquation(source, inlineOrBlock, baseline, displayStyle, sourceVersion)` is canonical. Render through KaTeX bundled locally with no network dependency, with allowlisted macros and strict size/time limits. Cache render output keyed by source + renderer version; never make the cache authoritative. Export equations to PDF as vector/path or selectable text where possible; preserve source in NoteBlock export metadata. This supports AI output, CAS input, graph source and later correction without raster loss. Whole-document LaTeX compilation is explicitly outside scope.

## 10. Floating notebooks and organization

Floating notebook means a second editor viewport connected to the same `DocumentRepository` and document ID. On tablet, implement a movable/resizable panel or split pane as a UI host, not a duplicated document. Route every edit through the shared command/repository layer; lock per document only during commit and broadcast in-memory changes to both views. Persist window geometry and pinned notebook IDs in preferences. Start with one secondary notebook instance; multiple floating editors create focus, memory and concurrent undo complexity.

Organization uses a generic `Notebook` tree with arbitrary folder nodes and notebook leaves (or notebook-capable nodes), not mandatory School→Subject→Unit levels. Add descriptions, icon/color/cover, tags, order, dates, bookmarks, pin and recent state. Breadcrumbs derive from parent IDs. Cross-notebook links are stable `(notebookId,pageId,objectId)` references and degrade gracefully on deletion. Search should index typed text and extracted PDF text first; handwriting OCR indexing is an opt-in background operation.

## 11. Graphs, diagrams and tables

- **Graphs:** `Graph` stores expression AST/source, optional parameterized/implicit definitions, axis ranges, ticks/grid/labels, colors and points/overlays. Render adaptively to vector/canvas and retain source. Start with explicit `y=f(x)` and multiple functions; then parametric, implicit and inequality support. Root/intersection/tangent/shading tools are optional follow-ups. Never trust arbitrary AI code for plotting.
- **Diagrams:** create structured nodes, connectors, labels and groups. Start with arrows, shapes, coordinate axes, vectors, triangles/circles, flowchart/mind-map templates. Domain packs for circuits, ray diagrams, chemistry structures and biology illustrations are incremental. AI returns diagram JSON with a preview, user approves it; keep components individually editable. Raster image generation may be a reference only, never the canonical scientific diagram.
- **Tables:** verify Xnotes tables can resize, edit, serialize and export. If not, add `Table` object with row/column IDs, cell content as safe rich text/LaTeX, dimensions and style. Selection, resize and row/column edit operations are commands. Handwriting in cells is optional; first support text/math and AI-filled cells.

## 12. Import, export, sync and Windows access

### Documents

PDF: preserve original bytes and page size; render a background per page; keep note objects layered and editable; export annotations into a PDF copy. Separate crop/selection rendering from screen snapshots so AI captures at known resolution. Validate encrypted/password-protected PDFs and disclose unsupported content.

DOCX: Phase 6 visual import converts to fixed pages/PDF and overlays native annotation objects. Local LibreOffice on desktop is suitable for a conversion tool; a tablet service is optional and requires explicit file transfer. Editable DOCX parsing is deferred because layout fidelity, equations, tables and fonts expand scope substantially. Image import uses content-type/decoder validation, size limits and orientation correction.

### Synchronization

Do not build sync in Phase 1. Later, sync a versioned manifest and immutable document revisions plus hashed attachment blobs. Use a user-chosen provider (Drive or WebDAV/Nextcloud) behind `SyncProvider`; avoid a bespoke multi-user backend. On a changed remote ETag, download and compare base revision. If both sides changed, create a clearly named conflict copy preserving both entire notebooks; never last-write-wins silently. Merge metadata only when independent fields/IDs are safe. Tombstones represent deletion and require explicit retention policy. Resume uploads, verify hashes, encrypt local/cloud payloads if provider is not trusted, and keep exported backup independent of sync.

```mermaid
flowchart TD
  Local[Local notebook revision] --> Manifest[Versioned manifest + hashes]
  Manifest --> Compare{Remote base matches?}
  Compare -->|yes| Upload[Upload immutable blobs and new manifest]
  Compare -->|no, local unchanged| Download[Download remote revision]
  Compare -->|no, both changed| Conflict[Create conflict copy; retain both]
  Upload --> Ack[Record acknowledged revision and ETag]
  Download --> Validate[Verify hashes/schema then atomic install]
```

### Windows reader

First deliver a read-only, responsive web reader that can browse hierarchy, search, display ink/equations/PDF backgrounds/AI responses/graphs/tables/diagrams, and export PDF. Define a versioned JSON manifest plus binary asset references generated by Android; use normalized document coordinates and renderer-independent primitives. Host locally or on user-controlled storage. Authentication is unnecessary for local export; if hosted, require authenticated access and HTTPS. Editing, AI, calculator and organizer are later optional scopes. This keeps the Windows deliverable independent from sync write conflicts.

## 13. Internal extensions, API and UI

Internal extension points: `EditorTool`, `DocumentObjectCodec`, `ObjectRenderer`, `MathEngine`, `RecognitionProvider`, `AiProvider`, `Importer`, `Exporter`, `SyncProvider`, `ToolbarAction`. Keep registration explicit and compile-time; no public third-party plug-in loading in initial release. Adv Notes’ HTML/Kotlin tool approach is useful research but dynamic tool JavaScript increases sandboxing and maintenance load for a solo project.

Key internal APIs:

```kotlin
interface DocumentRepository {
  suspend fun load(id: Id): Document
  suspend fun commit(id: Id, expectedRevision: Id, command: DocumentCommand): CommitResult
  fun observe(id: Id): Flow<DocumentSnapshot>
  suspend fun checkpoint(id: Id): CheckpointResult
}
interface DocumentCommand { val label: String; fun apply(document: Document): Document }
interface ObjectRenderer<T : DocumentObject> {
  fun draw(target: RenderTarget, obj: T, viewport: Viewport, quality: RenderQuality)
  fun hitTest(obj: T, point: DocPoint): Boolean
}
interface RecognitionProvider { suspend fun recognize(input: InkSelection, domain: Domain): RecognitionResult }
interface Importer { fun supports(mimeType: String): Boolean; suspend fun import(source: InputStream): ImportResult }
```

The editor remains clean: visible compact toolbar for pen, highlighter, eraser, undo/redo and lasso; advanced tools (AI, math, LaTeX, graph, diagram, table, floating notebook) live in expandable actions. The AI bubble remains small and page-bound. Math UI accepts ink/typed/LaTeX and shows exact/numerical output with Insert. The notebook browser offers breadcrumbs, hierarchy, pinned/recent, tags and global search.

## 14. Test and performance strategy

Testing is required for architecture confidence even though this report makes no code changes. Preserve candidate tests, then add:

- **Document:** round-trip every object and attachment; schema migration fixtures; corruption and truncated-file recovery; unknown optional object forward compatibility.
- **Commands:** property tests for undo/redo inverse, atomic multi-object insertion, transform bounds and lasso hit tests.
- **Persistence:** forced process death during checkpoint, disk full, concurrent floating editors, interrupted rename, index rebuild and backup restore.
- **AI:** provider contract fixtures, streaming cancellation, malformed JSON, prompt injection in imported text, malicious URLs, invalid dimensions, rejected operation, offline/timeout/error states; assert no mutation before approval.
- **Math:** curated school/early university corpus with exact, approximate, unsupported and invalid cases; expression parser fuzzing and time/resource caps.
- **Rendering:** image snapshots at scale/orientation, vector/PDF export fidelity, long-document culling, selected object movement and pressure curves.
- **Device:** Galaxy Tab S7 plus at least one current Android device; S Pen pressure, hover, side button, palm rejection, portrait/landscape, PDF and memory stress. Compare against a baseline writing app by recording input-to-visible-ink frame timing and dropped frames; define budgets after measurement rather than inventing a millisecond guarantee.
- **Integration:** import/export round trips and Windows reader rendering fixtures. Sync fault injection only when Phase 6 begins.

Suggested release gate: no lost committed strokes in crash/reopen trials; all content remains readable after migration; no visible rendering regressions against a fixed pressure/zoom corpus; pen input stays on-frame in a sustained session on target hardware. Record quantitative p50/p95 input-to-render delay and memory/CPU, with hardware/software build noted.

## 15. Security and offline operation

Core note writing, reading, organization, LaTeX rendering, tables, basic diagrams/graphs, local calculation, PDFs already downloaded, and cached AI responses must work offline. Recognition can work offline after its model is installed; cloud math recognition and multimodal AI need network. Offline state should be explicit and non-blocking.

Use app-private storage unless user-selected folder interoperability is important; if using SAF/document providers, handle revoked access and partial writes. Encrypt backups and secrets; consider at-rest document encryption only after threat model because it complicates recovery and search. Validate imported files, decompression sizes, embedded resources and file paths; prevent zip-slip. Do not execute macros/scripts from documents. Avoid analytics by default. Provide delete/export/backup controls and test them.

## 16. Dependency roadmap

```mermaid
flowchart LR
  Audit[Phase 0: fork audit + device baseline] --> Core[Phase 1: editor, storage, commands]
  Core --> Model[Typed object and schema boundary]
  Model --> AI[Phase 2: region AI, bubbles, approved insertion]
  Model --> Math[Phase 3: LaTeX and CAS]
  Math --> Recognize[Math handwriting recognition]
  Core --> Library[Phase 4: hierarchy and floating editors]
  Model --> Structured[Phase 5: graph, table, diagrams]
  Model --> Export[Phase 6: import/export]
  Export --> Sync[Sync]
  Export --> Reader[Windows read-only reader]
  Sync --> Office[Phase 7: Office and advanced integrations]
```

### Phased roadmap and effort

Effort is one experienced developer’s full-time equivalent, excluding learning time, support and store release process. Ranges include integration and documentation, not just coding.

| Phase | Deliverable and exit condition | Effort |
|---|---|---:|
| **0 Repository evaluation** | Build Xnotes; audit license/dependencies/format/storage; profile Tab S7 and test PDF/stylus; compare fork points; decide go/no-go. | 2–4 weeks |
| **1 Core editor foundation** | Fork pinned upstream; reliable saves/recovery; document repository and command boundary; preserve ink; baseline tests/metrics; minimal object extension. | 2–4 months |
| **2 AI integration** | Lasso crop + structure; one provider; streaming/status; persisted bubbles; safe response UI; proposal validation and atomic approved insertion. | 2–3 months |
| **3 Mathematical tools** | LaTeX object/edit/render/export; deterministic CAS prototype and common operations; result insertion; math-recognition adapter and correction flow. | 3–5 months |
| **4 Academic productivity** | Arbitrary hierarchy, metadata/search/bookmarks; shared repository with floating/split editor and pinned reference notebooks. | 1.5–3 months |
| **5 Structured content** | Editable graphs and tables, shape foundations, initial template diagrams, AI proposal previews. | 2–4 months |
| **6 Documents/computer access** | PDF hardening; DOCX visual import; portable export; Windows read-only browser/search/export; optional one-provider sync with conflict copies. | 3–6 months |
| **7 Optional integrations** | Microsoft Graph, advanced domain diagrams, more recognition/AI providers, desktop editing, public plug-in interface if needed. | 2–5+ months |

Ranges overlap because phases can reveal rework. Broad coverage of every diagram domain and accurate math recognition could exceed estimates materially. At 10–15 productive hours/week, multiply full-time month estimates by roughly 2.5–4.

## 17. Cost estimate

Costs are variable and should be rechecked at implementation. A personal local-first app can have **$0/month mandatory infrastructure** before sync/hosting. The AI provider is usage-based. As an illustrative calculation only, a 4,000-token input + 1,000-token output request at the published GPT‑4.1 mini rates of $0.40/1M input and $1.60/1M output costs about **$0.0032**; 500 similar requests/month is about **$1.60**. Image tokenization, longer context and newer model rates alter this. Set monthly caps and track average cost per task. [OpenAI published model pricing](https://openai.com/index/gpt-4-1/).

| Item | Early personal use estimate | Notes |
|---|---:|---|
| Local storage, calculator, renderer | $0/month | Device and backup drive costs excluded. |
| AI API | $0–$20/month typical budget cap | Depends on provider/model, images, request count and response length. BYOK avoids operating a shared credential service. |
| Digital ink recognition | Usually no per-request cloud fee in the ML Kit client model; model download consumes storage/network | ML Kit language models are on-demand downloads (Google docs estimate around 20 MB/model); math recognition provider may charge separately. |
| Domain / static Windows reader | $0–$15/month | Can remain local; custom domain/hosting is optional. |
| Sync storage | $0 initially; $0–$25/month at hobby scale | User-owned Drive/Nextcloud or free tier may suffice. Supabase Free has quotas and pauses inactive projects; Pro pricing begins around $25/month on the pricing page, so avoid adding it without need. [Supabase pricing](https://supabase.com/pricing). |
| DOCX conversion | $0 using local desktop LibreOffice; otherwise variable | Hosted conversion adds service and privacy costs. |
| Microsoft Graph | Often no separate API charge for ordinary delegated file access, but account/storage entitlements apply | Requires user account/consent and may require tenant admin consent in some scenarios; verify current Graph limits and terms before implementation. |

No backend is recommended for Phase 1. Do not estimate commercial service capacity from the personal-use numbers above.

## 18. Risks and mitigations

| Risk | Mitigation |
|---|---|
| Xnotes format does not expose suitable extensibility | Inspect codec/schema in Phase 0; prototype one typed object and round trip before selecting fork. Maintain a thin adapter rather than duplicating canonical documents. |
| Upstream changes conflict with fork | Pin a commit, keep fork-specific code in small packages, document rebase cadence; do not carry cosmetic divergence. |
| Pen responsiveness regresses | Protect hot path, establish Tab S7 baseline before edits, profile after each renderer/storage change, preserve Xnotes implementation unless measured need. |
| Corruption or lost strokes | Atomic generation writes, checkpoint/recovery snapshots, fault-injection tests, portable backups and recovery UX. |
| CAS scope too large or Android packaging heavy | Explicit supported subset; prototype startup/size/perf; typed unsupported status; avoid arbitrary Python execution. |
| Math recognition unreliable | Confidence and correction UI; preserve strokes; provider interface; user confirmation; do not auto-replace. |
| AI hallucinated operations or leaks data | Explicit send action, selection preview, restricted tool schema, validate and require approval; no shared API key in APK. |
| Provider API/model churn | Keep prompts and adapters isolated; store provider/model metadata; fixture tests; one provider initially. |
| Sync conflict loses work | Revision hashes and conflict copies; never silent last-write-wins; sync remains deferred until persistence mature. |
| Feature scope exceeds solo capacity | Maintain phase gates; launch after Phase 3 or 4 with core quality; defer Office, full diagram breadth and editing web client. |
| License incompatibility in reused code/assets | Inventory SPDX/license for every direct/transitive dependency, fonts, assets and copied snippets. MIT top-level Xnotes does not automatically license dependencies. GPL code reuse requires a deliberate distribution decision. |

## 19. Decisions requiring developer approval

These are concrete choices for the developer to ratify before implementation proceeds beyond the reversible prototypes:

1. **Foundation:** approve Xnotes MIT fork, conditional on Phase 0 build/Tab S7/storage-format audit. If any gate fails, compare Adv Notes and a minimal new shell around the ink engine.
2. **Distribution/license policy:** decide whether NoteBlock will remain open source and what license it will use; inspect all dependencies before release.
3. **Document compatibility:** decide whether preserving `.xnote` and PDF as primary formats is acceptable, and whether `.sdocx` import is important enough to add reverse-engineered support.
4. **AI privacy and spend:** choose BYOK provider(s), default retention, monthly cap, whether cloud transmission is opt-in per request, and whether local vision models are in scope.
5. **Math engine:** authorize a bounded SymPy runtime experiment versus an Android-native CAS; choose acceptable APK size/startup tradeoffs.
6. **Recognition:** choose a math recognition provider after a representative handwriting trial and privacy/price review.
7. **Sync:** choose no sync initially (recommended), then later user Drive/WebDAV/Nextcloud, or a hosted service; define encryption and backup expectations.
8. **Windows deliverable:** approve read-only web viewer as minimum and decide whether exports may be manually copied or require sync.
9. **DOCX:** approve visual conversion first and decide whether conversion may use a desktop companion/service.
10. **Release scope:** set a stopping line for first usable release—recommended core editor + robust local data + AI bubbles + calculator/LaTeX, with hierarchy and floating editor staged according to personal value.

These decisions do not block the Phase 0 inspection, a local proof of concept for object serialization, or Tab S7 profiling.

## 20. Source list

Repository evidence and time-sensitive facts were reviewed on **14 December 2026**. Review all candidate branches and prices again before implementation.

- [Xnotes repository and README](https://github.com/shardulvs/xnotes-android) — repository structure, stack, feature descriptions, MIT metadata.
- [Xnotes releases](https://github.com/shardulvs/xnotes-android/releases) — recent PDF and editor changes.
- [Xnotes F-Droid listing](https://f-droid.org/packages/com.xnotes/) — Android minimum version and reproducible-build distribution metadata.
- [Adv Notes repository](https://github.com/moondotgz/adv-notes) — MIT metadata, code layout and README feature/architecture claims.
- [Saber repository](https://github.com/saber-notes/saber) — Flutter targets, GPL-3.0 metadata and project scale.
- [Saber privacy policy](https://github.com/saber-notes/saber/blob/main/privacy_policy.md) — sync encryption and metadata disclosures.
- [Inklus repository](https://github.com/Pedroj-64/inklus) — Flutter targets, GPL-3.0 metadata, README architecture and advertised study tools.
- [Android Ink API guide](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/about-ink-api) — Android low-latency ink support.
- [ML Kit Digital Ink Recognition for Android](https://developers.google.com/ml-kit/vision/digital-ink-recognition/android) — stroke input, model availability and downloads.
- [SymPy project](https://www.sympy.org/) and [GitHub license statement](https://github.com/sympy/sympy) — Python CAS and BSD licensing.
- [KaTeX repository/license](https://github.com/KaTeX/KaTeX) — math renderer and MIT licensing.
- [OpenAI API pricing announcement](https://openai.com/index/gpt-4-1/) — illustrative GPT-4.1 family rates; use current pricing when implementing.
- [Supabase pricing](https://supabase.com/pricing) — illustrative hobby backend limits and plan costs.

---

**Coverage note:** This report addresses the PDF’s 40 deliverables across sections 1–20. Feature statements are labeled by evidence status and the candidates’ repository descriptions are not presented as Tab S7 performance validation.
