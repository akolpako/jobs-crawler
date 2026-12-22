# Recorded answers of Anthropic

Invented answers in the shape the public documentation of the Claude API gives for the Messages API
(`POST /v1/messages`), the list of models (`GET /v1/models`) and its errors. No answer was taken from a real
request: ids, texts, companies, request ids and token counts are made up. Fields the server does not read are
left out.

`message-search-error.json` follows the error of the web search tool inside an answer of status 200
(`web_search_tool_result_error` with an `error_code`), as the page of the web search tool describes it.

`message-pause-thinking.json` is a paused turn that begins with a `thinking` block, its text empty and its reasoning
in the `signature`, as the page on preserved thinking describes it. The API takes such a block back only unchanged.

`message-schema-failed.json` is an answer of status 200 the provider could not bring into the schema of a strict tool
(`schema_enforcement_failed`), as the migration guide of Claude Opus 5.6 describes it: the call in it is cut short.
