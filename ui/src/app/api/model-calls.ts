import { Schemas } from './schemas';

/** The model calls of a built-in run and its retries by reason (`GET /api/runs/{id}/model-calls`). */
export type ModelCalls = Schemas['ModelCallsResponse'];
/** One call to the model: what it asked, what came back and what of it the run took. */
export type ModelCall = Schemas['ModelCallBody'];
/** A place of a call that has no answer the server took: the key of its spelling and why. */
export type WrongPlace = Schemas['WrongPlaceBody'];
/** The calls that asked again for one reason; a call asked again for several counts under each. */
export type ModelRetry = Schemas['RetryBody'];
export type CallErrorKind = Schemas['CallErrorKind'];
export type ProviderFailure = Schemas['ProviderFailure'];
/** The answer of a call while it is kept (`GET /api/runs/{id}/model-calls/{callId}/answer`). */
export type ModelAnswer = Schemas['ModelAnswerResponse'];
