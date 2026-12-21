# FR-04 to FR-10 implementation report

20 December 2026. Working tree: `xnotes-android` (uncommitted, including earlier FR-02/FR-03 work).

## Work completed in this pass

| Requirement | Status | Work and evidence |
| --- | --- | --- |
| FR-04 AI answer insertion | Partial | Bubble answers open an editable review dialog before insertion. The user chooses below the source or page center, and may split blank-line blocks into separate editable text objects. A split insertion uses one undo command. Infinite canvas insertion now targets the canvas. Markdown lists, tables and LaTeX flow through the existing rich text renderer. |
| FR-05 calculator | Partial | Added a deterministic offline engine for rational arithmetic, scientific notation, powers, common scientific functions, and a small LaTeX arithmetic subset (`\\frac`, `\\sqrt`, multiplication and division symbols). Exact and numerical values are selectable; invalid, unsupported and computation errors are distinct. Calculator is in both editor insert menus and can insert an editable result. An optional Vercel SymPy endpoint now supports simplify, expand, factor, solve, differentiate and integrate when connected. |
| FR-06 handwritten math recognition | Partial | Added a provider boundary and an OpenAI image recognition implementation. Selection menus and the screenshot bar can send handwriting for recognition. The result appears as editable LaTeX source with a rendered preview, and can be inserted or sent to the calculator. This currently uses the selected image, not digital ink stroke data. |
| FR-07 native LaTeX | Existing, verified | The editor already stores LaTeX in rich text runs and renders inline and display math. The relevant layout test passed. The new recognition flow inserts source-preserving display math. Independent transformable equation objects and direct graph generation remain open. |
| FR-08 floating editable notebooks | Existing split view only | The app has two editable panes, but no movable, resizable floating notebook window. No FR-08 implementation was added in this pass. |
| FR-09 hierarchy | Existing partial implementation | The browser already has nested folders, breadcrumbs, search, recent notes, pinned notes and pinned folders. Rich metadata such as descriptions, tags, icons, covers, custom ordering and backlinks remain open. |
| FR-10 PDF and DOCX | PDF verified; DOCX integration built, not yet tested live | PDF import, page annotation and export are already implemented; PDF tests passed. Added a Word import action that sends DOCX directly to CloudConvert through a Vercel-created upload form, polls for completion, checks the returned PDF, then passes it to the existing PDF import flow. Live conversion still needs a deployed service and CloudConvert credentials. |

## Verification

- `:app:compileDebugKotlin --offline`: passed repeatedly after integration changes.
- Focused calculator, recognition and AI block splitting unit tests: passed.
- Focused native LaTeX and PDF tests: passed.
- `:app:assembleDebug --offline`: passed. APK installed on connected Galaxy Tab S7; app process launched and remained alive.
- Full `:app:testDebugUnitTest --offline`: 2,770 of 2,774 tests passed. Four tests outside the changed features failed: one template test assumes LF line endings although the generated asset has CRLF on Windows; three `SessionStoreTest` cases fail at `load()!!` after no session file is written. `SessionStore` uses Android `AtomicFile` in these local JVM tests, which may explain the latter failures, but that cause has not been confirmed. No code in those areas was changed in this pass.
- `git diff --check`: passed.
- After your clarification, the Android app compiled and assembled again; the final debug APK installed and launched on the Tab S7.
- New Vercel service: `python -m py_compile app.py` and three local `unittest` cases passed (algebra, request authentication and DOCX job contract). No live CloudConvert request was possible without credentials.

## Remaining work to meet the requirements fully

- FR-04: structured graph/diagram/table proposals, space detection and faithful insertion of each object type.
- FR-05: the offline engine still needs symbolic algebra, calculus, matrices, vectors, complex numbers, numerical equation solving and wider LaTeX support. The optional online service covers some of these but does not replace the offline path.
- FR-06: stroke-aware recognition, replace-original action, recognition accuracy evaluation and graph handoff.
- FR-07: stand-alone equation objects with independent transforms and source-preserving PDF export verification.
- FR-08: floating multi-editor window with synchronized original document state and automatic saving.
- FR-09: metadata, tags, custom ordering, backlinks and lesson navigation.
- FR-10: live DOCX conversion test and formatting fidelity review on representative handouts, including images, tables and equations. The Vercel service and CloudConvert credentials are not yet configured or deployed.

## Updated architecture after your clarification

- The basic calculator is always available offline. Advanced symbolic operations can use a Vercel-hosted SymPy service when connected.
- Word conversion can use an online provider. The tablet uploads directly to CloudConvert, avoiding Vercel's default function request size limit. The Vercel service keeps the CloudConvert API key server-side and authenticates Android requests with an encrypted device token.
- Deployment instructions are in `noteblock-service/README.md`. The service has not been deployed because no Vercel project or CloudConvert API key is configured in this workspace.
