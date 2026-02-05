# Nextcloud Server Setup for E2E Tests

## Required Boards

The following boards must exist on the Nextcloud server before running E2E tests.

### 1. `stack_tests`
- **Used by:** `StackE2ETest`, `StackOfflineE2ETest`
- **Stacks:** None required (tests create and delete their own)
- **Note:** Auto-created if missing
- **Export:** `stack_tests.json`

### 2. `card_tests`
- **Used by:** `CardE2ETest`, `CardOfflineE2ETest`, `CardDetailE2ETest` (tests 8-9, 13)
- **Stacks:**
  - `stack1` (must be empty before each run)
  - `stack2` (must be empty before each run)
- **Note:** Must be created manually. Tests do NOT auto-create this board.
- **Export:** `card_tests.json`

### 3. `Welcome to Nextcloud Deck`
- **Used by:** `BoardDetailsE2ETest`
- **Note:** This is the default board created by Nextcloud Deck on first use. Should already exist.

### 4. `filter_tests`
- **Used by:** `FilterE2ETest`, `ViewOptionsE2ETest`, `CardDetailE2ETest`
- **Export:** `filter_tests.json`
- **Custom labels:** `Bug` (red CC3131), `Feature` (green 31CC7C)

#### Stack: `main` (11 cards)

| # | Card Name | Labels | Assigned | Done | Due Date | Archived |
|---|-----------|--------|----------|------|----------|----------|
| 1 | Active Simple | — | — | — | — | — |
| 2 | Active Bug | Bug | — | — | — | — |
| 3 | Active Feature | Feature | — | — | — | — |
| 4 | Active Both Labels | Bug, Feature | — | — | — | — |
| 5 | Active Assigned | — | owner | — | — | — |
| 6 | Active Bug Assigned | Bug | owner | — | — | — |
| 7 | Active With Due | — | — | — | 2026-02-11 | — |
| 8 | Active No Due | — | — | — | — | — |
| 9 | Done Simple | — | — | yes | — | — |
| 10 | Done Bug | Bug | — | yes | — | — |
| 11 | Done Assigned | — | owner | yes | — | — |

#### Stack: `view options` (3 cards)

| # | Card Name | Image Attachment | Archived |
|---|-----------|-----------------|----------|
| 1 | Card With Image | yes | — |
| 2 | Archived Simple | — | yes |
| 3 | Archived With Image | yes | yes |

**Note:** Cards in `filter_tests` are read-only. Tests only verify visibility — they do not create, modify, or delete cards.
`CardDetailE2ETest` tests 8-9, 13 use `card_tests` board to create temporary cards for modification tests (mark done, edit description, add/delete comments).
