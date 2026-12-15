# Code style of the server

Rules for the Java code. What the build checks is said at the rule; the rest is checked by the review only.

## Nullness

Nullness is part of every signature. [NullAway](https://github.com/uber/NullAway) checks it on every `mvn compile`, except in test sources.

- **Non-null by default.** Every package has a `package-info.java` with JSpecify `@NullMarked` (`ArchitectureTest`). Do not write `@NonNull`.
- **Mark every nullable input and output with `@Nullable`** (`org.jspecify.annotations.Nullable`): parameters, return types, fields, record components. It stands right before the type: `public @Nullable String city()`, `static <E extends Enum<E>> @Nullable E parse(...)`. Its Javadoc says when the value is null: `{@code null} when the source does not give one`.
- **No null collections.** Return an empty list, set or map. A lookup that may find nothing returns `Optional`; fields and parameters do not use `Optional`.
- **Data of a status lives in the status.** A field that makes sense only in one status or after one stage is not a nullable field next to the status: it is a component of a sealed type, so a wrong combination does not build: `VacancyState.Rejected(reason, label, preparation)`, not a `@Nullable String rejectReason` beside a `VacancyStatus`. So are `Evaluation` and `RunState`. Readers switch over the type or take an `Optional` (`vacancy.preparation()`, `evaluation.findRating()`); documents, REST and MCP keep their flat nullable fields, and the adapter maps them. `@Nullable` stays for what does not follow from the status: facts a site did not give (`company`, `city`, `postedAt`), the id and version before the first save, a lease that may be released or run out in any status.
- **Check data from outside at runtime.** Static types do not protect against a Mongo document, an HTTP body or a site's response: constructors and `restore` factories validate with `Objects.requireNonNull` or explicit checks.
- **Read a nullable getter once.** NullAway does not assume two calls return the same value: copy it into a local, check the local, use the local.

## State

Several server instances may share one database, so the server keeps no state between calls.

- **Beans are stateless.** Every field in `application` and `adapter` is `final`, and nothing is `synchronized` (`ArchitectureTest`). Mutable collections in final fields are a review matter. Only objects of one call may change; `OBJECTS_OF_ONE_CALL` in `ArchitectureTest` lists them.
- **Documents carry a version.** A document that is read, changed and written back has a `@Version` field and is written with optimistic locking (`MongoOperations.save`); a stale write throws `ConcurrentUpdateException`. A use case that reads, changes and writes wraps it in `OptimisticRetry` and reads inside the retried block; a bulk change retries one document at a time.
- **Partial updates bump the version** (`$inc` on `version`), or a whole write of an older copy would undo them.
- **Uniqueness lives in indexes** (`MongoIndexes`), not in locks: one running run per stage, source and built-in run, one company per `nameKey`, one vacancy per posting of a source. A duplicate key means another instance got there first.
- **One collection at a time** on all instances through the `collect` lock (`CollectLock`, ShedLock in Mongo).

## Stored data

A stored document outlives the code that wrote it: a user updates to a newer version and expects the database to open.

- **A change starts on a database written by any earlier version,** with no step by hand.
- **A new field reads with a default** when a document lacks it; nothing more is needed.
- **A document the new code cannot read otherwise gets a `SchemaStep`:** appended to `SchemaSteps` with the next number, `SchemaSteps.LATEST` moved to it, safe to run again, with a test that runs it on a document of the old shape. How the steps run is in [architecture.md](architecture.md#changing-the-stored-documents).
- **A step that reached `main` is never edited, removed or renumbered.** Databases have gone through it: a fix is a new step.
- **A field is not renamed and does not change its meaning in place.** Add the new one, move the data in a step, drop the old one in the same step.
- **What users keep outside the database holds to the same rule:** an export archive of an older `schemaVersion` still imports.
- **A preset directory is the exception.** Loading one at start (`JOBS_PRESET`) is a tool for tests, the test stand and a demo copy, not a way to keep a configuration: its format may change, and `presets/example` changes with it in the same commit.
- **There is no way back, and none is promised.** A server older than its database does not start; two versions of the server never share a database. The way back for a user is the backup taken before the update.

Wrong:

```java
record SourceDocument(String id, List<String> searchWords) {}   // renamed from `keywords`: stored sources lose theirs
```

Right:

```java
record SourceDocument(String id, List<String> searchWords) {}   // and a SchemaStep that moves `keywords` to it
```

## Design

- **One reason to change a class.** A use case service orders the steps of one use case; a separate concern (the run journal of a stage, a cache of companies for one call) is its own class. A rule that changes an entity's state lives in the domain type, not in the service.
- **Size is a signal.** About 300 statements in a class and 30 in a method, cognitive complexity below 15, at most 5 parameters (record components do not count). PMD (`config/pmd/ruleset.xml`) fails the build past them: split the class or method, or bring the parameters together in a record. A justified exception is a `@SuppressWarnings("PMD.<Rule>")` on that one class or method with the reason in a comment next to it, never a looser threshold.
- **Javadoc says why, not what.** Only on public API and only where the name and the types do not say everything. No references to a plan or to documents outside the repository, no retelling of the signature and no history of the decision; that is in the commit.
- **One file per carried type.** Views and DTOs of a resource live in their own files next to the tool or controller that uses them. A nested type is a private detail of one class; in `adapter.in` it is never `public` (`ArchitectureTest`).
- **A package per resource.** Each layer splits into the same resources, listed in [architecture.md](architecture.md). A new class goes into the package of its resource; a new resource is a new package in each layer it reaches. Within a layer the resources depend on each other one way only (`ArchitectureTest`); a type another resource needs is `public`, the rest stay package-private. A package past 30 files splits into sub-packages named after its parts, or records why it does not.
- **Flat control flow.** Return early instead of nesting `if`s, no `else` after `return` or `throw`. A `switch` over an enum or a sealed type is an exhaustive switch expression without `default`. A private method does one step and is named after its intent.

## Refusals

A refusal, which the client must fix, and a fault of the server have different types.

| What | Type | Answer |
|---|---|---|
| wrong data | `InvalidValueException` | REST 400 |
| the state does not allow the change | `IllegalTransitionException` | REST 409 |
| a refusal of a port | `UnknownVacancyException`, `ConcurrentUpdateException`… | its own status |
| a broken invariant, Mongo document or source answer | `IllegalArgumentException`, `IllegalStateException`, any other | REST 500, MCP a general error text; `log.error` with the stack |

REST and MCP catch only the refusals, never `RuntimeException` or the two standard ones. The message of a refusal goes to the client as it is, in the user's main language, so it carries a `Message` (a key and its values), not a ready text. `getMessage()` is the English text for the log.

To add one:

1. Put a constant in the enum of keys of its resource, next to the code that refuses (`VacancyRefusal`, `ConfigRefusal`…; key `<resource>.<what>`).
2. Write its template in `messages.properties`, `messages_ru.properties` and `messages_de.properties` of `src/main/resources/i18n/` (`MessageCatalogTest` compares them). It is a `MessageFormat`: an apostrophe is `''`, and input of the user or the agent is a value `{0}`, never part of the template. No word agrees with a number: the number stands after a colon or as a quantity (`characters: 120`).
3. Throw it: `new InvalidValueException(VacancyRefusal.NOT_LINKED.with(id))`.
