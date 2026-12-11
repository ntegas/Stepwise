# Prompts for passing the design to agents

## A. Codex / Claude Code with repo access (preferred)
> Прочитай `/CLAUDE.md`, затем `/ANTI_ERROR_STANDARD.md` целиком. Затем `/docs/design/DESIGN_HANDOFF.md` и HTML-макет `/docs/design/ui/Today.dc.html`. Реализуй экран Today на Jetpack Compose в `:feature:today` по макету: используй токены и компоненты `:core:designsystem` (добавь недостающие из §3 handoff), строки только через ресурсы ru/en. Пункты из §7 handoff НЕ менять без моего решения — перечисли, какие из них затрагивает этот экран, и жди ответа. Перед пушем пройди sweep из ANTI_ERROR_STANDARD §15.

(Replace `Today` with the next screen following §8 of the handoff: one screen per task.)

## B. Chat without repo access (ChatGPT / claude.ai)
Attach: `DESIGN_HANDOFF.md` + the one screen's `.dc.html` (+ a screenshot of it if you have one) and send:
> Это предложение по редизайну Android-приложения Stepwise (Compose). Приложенный `.dc.html` — HTML-макет одного экрана (читай вёрстку, тексты и ссылки `href` как переходы; не копируй как есть). По `DESIGN_HANDOFF.md` §4 найди соответствие в коде и опиши/напиши Compose-реализацию с токенами из §2. Не придумывай данные и не меняй решения из §7 — выпиши конфликты вопросами.

## C. Design review
> Сравни макет `<файл>.dc.html` с текущим экраном в коде. Дай список расхождений (структура, переходы, тексты, состояния) и что именно менять, по приоритету.
