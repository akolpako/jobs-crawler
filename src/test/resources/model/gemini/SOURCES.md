# Answers of Google Gemini

Invented answers in the shape the public documentation of the Gemini API gives for the Interactions API
(`POST /v1beta/interactions`), the list of models (`GET /v1beta/models`) and the errors. No answer was taken from a
real request: ids, texts, companies, signatures and token counts are made up. Fields the server does not read are
left out.

`response-search.json` follows the page of grounding with Google Search: a `google_search_call`, a
`google_search_result` with the search suggestions as HTML, and `url_citation` annotations on the text of the answer.

Google documents no error for a key without Google Search and no words of a quota of zero in this API. The messages of
`error-zero-quota.json`, `error-unnamed-quota.json`, `error-search-paid.json` and `error-failed-precondition.json` are
made up.
`error-wrong-key.json` has the older shape of Google's errors.
