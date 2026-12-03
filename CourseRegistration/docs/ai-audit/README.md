# AI Usage Audit Log

This directory is the centralized, append-only record of AI-assisted code changes
in this repository. It exists to preserve provenance: what was asked, what the AI
suggested, what the developer actually kept, and how the result was verified.

## Rules

1. **Append-only.** Never edit or delete a committed entry to change history.
   If an entry was wrong, add a new entry that supersedes it and link to it.
2. **One file per meaningful change.** Name entries
   `entries/YYYY-MM-DD-short-slug.md` (e.g. `2026-12-03-spring-boot-setup.md`).
   Multiple AI interactions that produced one logical change may share an entry.
3. **Never fabricate.** Record only prompts, suggestions, decisions, and test
   results that actually happened. If verification was not run, write
   `NOT_RUN` — do not guess.
4. **No secrets.** Never include credentials, tokens, API keys, connection
   strings with passwords, or other sensitive data in prompts or responses.
   Redact them if they appeared in the original exchange.
5. **Distinguish AI output from developer edits.** Quote or closely paraphrase
   the AI's original suggestion; describe developer modifications separately.

## Entry format

Copy `TEMPLATE.md` for each new entry and fill every field:

- **Prompt** — the original request given to the AI, verbatim where practical.
- **AI Response** — the relevant suggestion or a concise summary of it.
- **Decision** — one of `ACCEPTED`, `EDITED`, `PARTIALLY_ACCEPTED`, `REJECTED`.
- **Changes** — developer modifications and every affected file/class.
- **Verification** — commands/tests run and their actual results, including
  failures. Use `NOT_RUN` if nothing was executed.
- **Reference** — commit hash, PR number, or ticket ID, if available.

Rejected suggestions and failed verification MUST still be recorded — that is
the point of the audit trail.

## Maintaining the log

- Add an entry in the same commit (or PR) as the code change it describes.
- Entries are self-describing and discoverable by their date-prefixed filename;
  no index file needs to be maintained.
- Review entries during code review alongside the diff they describe.
