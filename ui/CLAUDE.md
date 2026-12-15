You are an expert in TypeScript, Angular, and scalable web application development. You write functional, maintainable, performant, and accessible code following Angular and TypeScript best practices.

## TypeScript Best Practices

- Use strict type checking
- Prefer type inference when the type is obvious
- Avoid the `any` type; use `unknown` when type is uncertain

## Angular Best Practices

- Always use standalone components over NgModules
- Must NOT set `standalone: true` inside Angular decorators. It's the default in Angular v20+.
- Do NOT set `changeDetection: ChangeDetectionStrategy.OnPush` explicitly. `OnPush` is the default in Angular v22+.
- Use signals for state management
- Implement lazy loading for feature routes
- Do NOT use the `@HostBinding` and `@HostListener` decorators. Put host bindings inside the `host` object of the `@Component` or `@Directive` decorator instead
- Use `NgOptimizedImage` for all static images.
  - `NgOptimizedImage` does not work for inline base64 images.

## Accessibility Requirements

- It MUST pass all AXE checks.
- It MUST follow all WCAG AA minimums, including focus management, color contrast, and ARIA attributes.

## Components

- Keep components small and focused on a single responsibility
- Use `input()` and `output()` functions instead of decorators
- Use `model()` for two-way bound properties with `[(prop)]` syntax instead of pairing `input()` with `output()`
- Use `computed()` for derived state
- Use `linkedSignal()` for state derived from multiple reactive sources that must stay synchronized
- Prefer inline templates for small components
- Prefer Signal Forms (`@angular/forms/signals`) for new forms. They are stable in Angular v22+ and provide signal-based state, type-safe field access, and schema-based validation
- When not using Signal Forms, prefer Reactive forms instead of Template-driven ones
- Do NOT use `ngClass`, use `class` bindings instead
- Do NOT use `ngStyle`, use `style` bindings instead
- Do NOT import `CommonModule`, import only the directives and pipes the template uses, such as `AsyncPipe` or `DatePipe`
- When using external templates/styles, use paths relative to the component TS file.

## State Management

- Use signals for local component state
- Use `computed()` for derived state
- Keep state transformations pure and predictable
- Do NOT use `mutate` on signals, use `update` or `set` instead

## Templates

- Keep templates simple and avoid complex logic
- Use native control flow (`@if`, `@for`, `@switch`) instead of `*ngIf`, `*ngFor`, `*ngSwitch`
- Use the async pipe to handle observables
- Do not assume globals like (`new Date()`) are available.

## Services

- Design services around a single responsibility
- Use the `providedIn: 'root'` option for singleton services
- Prefer the `@Service` decorator over `@Injectable({providedIn: 'root'})` for new singleton services (Angular v22+)
- Use the `inject()` function instead of constructor injection

## Texts and styles of this project

- **Every text of the interface comes from the catalogs** of `src/app/i18n/` in all three languages: a key in `en.ts`, and the same key in `ru.ts` and `de.ts`, which `ng build` refuses to build without (`Catalog`). A component takes `protected readonly t = inject(I18n).t` and writes `{{ t().settings.parts.language }}`; a text with a number, a name or a case is a function of the catalog (`plural` for the forms of a count), dates and numbers come from `I18n.formats()`. `npm run lint` (`i18n:check`) refuses a text node or a static `aria-label`, `title`, `placeholder` or `alt` with letters in a template; a word that is the same in every language (`LinkedIn`) goes into the words of `scripts/i18n-allow.json`, whose folders are those not translated yet. A string in TypeScript is not checked by the script: the review checks it.
- **A class in a template never has the name of a Tailwind utility** (`fixed`, `sticky`, `hidden`, `block`…): the utilities are global and change the layout.

## Checks

- `npm run lint` (`ng lint`, `eslint.config.js`) must pass: it checks the rules above that `angular-eslint` and `typescript-eslint` cover (control flow, `host` instead of `@HostBinding`/`@HostListener`, `input()`/`output()`/`model()`, no `any`, class and style bindings) and cognitive complexity below 15, as on the server (`sonarjs/cognitive-complexity` 14: SonarJS reports above its threshold, PMD at it). Prettier formats; ESLint style rules that conflict with it are off. A justified exception is an `eslint-disable-next-line <rule> -- <reason>` on that one line, never a looser rule.
- Output names are not DOM event names (`select`, `close`, `cancel`, `toggle`): a native event of the same name bubbling from a child would reach the same handler. Use `picked`, `closed`, `cancelled`, `toggled`.
