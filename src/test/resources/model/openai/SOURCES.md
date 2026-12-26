# Answers of OpenAI

Invented answers in the shape the public documentation of the OpenAI API gives for the Responses API
(`POST /v1/responses`), the list of models (`GET /v1/models`) and its errors. No answer was taken from a real
request: ids, texts, companies, request ids, encrypted reasoning and token counts are made up. Fields the server
does not read are left out.

The `response-search*.json` answers follow the page of the web search tool: `web_search_call` items with an
`action` of the type `search` or `open_page`, the `sources` a request asks for with
`include: ["web_search_call.action.sources"]`, a feed such as `oai-weather` among them, and `url_citation`
annotations on the text of an answer.

The `error-credit-balance.json`, `error-insufficient-quota.json` and `error-spend-limit.json` refusals are
answered with status 429, told apart from a limit of requests by their `code` or `type`, as the page of error
codes describes them.
